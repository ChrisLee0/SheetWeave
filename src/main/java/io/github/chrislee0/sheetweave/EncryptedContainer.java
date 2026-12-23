package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

/** MS-CFB v3 layout for MS-OFFCRYPTO. Only EncryptedPackage can exceed the mini stream cutoff. */
final class EncryptedContainer {
    private static final int FREE=-1, END=-2, FAT=-3, DIFAT=-4;
    private static final String SPACE="StrongEncryptionDataSpace", TRANSFORM="StrongEncryptionTransform";
    private final ByteBuffer directory=buffer(3*512), mini=buffer(128*64), miniFat=buffer(512);
    private final int miniCount, packageCount, fatCount, difatCount;
    private final TempWorkbook.Generator payload;
    private final long length;

    private static ByteBuffer buffer(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static byte[] wide(String text) { return text.getBytes(StandardCharsets.UTF_16LE); }

    // DataSpaces strings carry a byte length and are padded to a four-byte boundary.
    private static ByteBuffer text(ByteBuffer b, String name) {
        byte[] value=wide(name);
        b.putInt(value.length).put(value);
        if (value.length%4!=0) b.putShort((short)0);
        return b;
    }

    private static int count(int size, int unit) { return (size+unit-1)/unit; }

    private void entry(int id, String name, int type, int left, int right, int child, int start, long size) {
        int offset=id*128;
        directory.position(offset);
        directory.put(wide(name));
        directory.position(offset+64);
        boolean red=id==2 || id==3 || id==7;
        directory.putShort((short)(2*name.length()+2)).put((byte)type).put((byte)(red ? 0 : 1))
            .putInt(left).putInt(right).putInt(child);
        directory.position(offset+116);
        directory.putInt(start).putLong(size);
    }

    private void storage(int id, String name, int left, int right, int child) {
        entry(id,name,1,left,right,child,0,0);
    }

    private void small(int id, String name, int left, int right, byte[] data) {
        int start=mini.position()/64, end=start+count(data.length,64);
        entry(id,name,2,left,right,FREE,start,data.length);
        mini.put(data).position(end*64);
        for (int i=start; i<end; i++) miniFat.putInt(i+1==end ? END : i+1);
    }

    EncryptedContainer(byte[] info, long length, TempWorkbook.Generator payload) throws IOException {
        if (length>0x7fffffffL) throw new IOException("Encrypted package exceeds the CFB v3 limit");
        this.length=length;
        this.payload=payload;
        // Each sibling tree is ordered by UTF-16 name length and then uppercase name.
        small(1,"EncryptionInfo",2,3,info);
        storage(2,"\006DataSpaces",FREE,FREE,5);
        small(4,"Version",FREE,FREE,text(buffer(76),"Microsoft.Container.DataSpaces")
            .putInt(1).putInt(1).putInt(1).array());
        small(5,"DataSpaceMap",4,6,text(text(buffer(112).putInt(8).putInt(1)
            .putInt(104).putInt(1).putInt(0),"EncryptedPackage"),SPACE).array());
        storage(6,"DataSpaceInfo",FREE,7,8);
        storage(7,"TransformInfo",FREE,FREE,9);
        small(8,SPACE,FREE,FREE,text(buffer(64).putInt(8).putInt(1),TRANSFORM).array());
        storage(9,TRANSFORM,FREE,FREE,10);
        ByteBuffer primary=text(buffer(200).putInt(88).putInt(1),"{FF9A3F03-56EF-4613-BDD5-5A41C1D07246}");
        small(10,"\006Primary",FREE,FREE,text(primary,"Microsoft.Container.EncryptionTransform")
            .putInt(1).putInt(1).putInt(1).putInt(0).putInt(0).putInt(0).putInt(4).array());

        if (length<4096) {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            payload.generate(bytes);
            small(3,"EncryptedPackage",FREE,FREE,bytes.toByteArray());
        }
        miniCount=count(mini.position(),512);
        packageCount=length<4096 ? 0 : (int)((length+511)/512);
        entry(0,"Root Entry",5,FREE,FREE,1,4,mini.position());
        if (packageCount>0) entry(3,"EncryptedPackage",2,FREE,FREE,FREE,4+miniCount,length);
        while (miniFat.hasRemaining()) miniFat.putInt(FREE);
        // FAT and DIFAT sectors must themselves be covered by the FAT.
        int f=0,d=0;
        while (f<count(4+miniCount+packageCount+f+d,128)) {
            f=count(4+miniCount+packageCount+f+d,128);
            d=count(Math.max(0,f-109),127);
        }
        fatCount=f;
        difatCount=d;
        if ((long)(4+miniCount+packageCount+f+d+1)*512>0x7fffffffL)
            throw new IOException("Encrypted file exceeds the CFB v3 limit");
    }

    private static int next(int i,int end) { return i+1==end ? END : i+1; }

    void write(OutputStream out) throws IOException {
        int packageStart=4+miniCount, fatStart=packageStart+packageCount, difatStart=fatStart+fatCount;
        ByteBuffer b=buffer(512);
        b.putLong(0xe11ab1a1e011cfd0L);
        b.position(24);
        b.putShort((short)0x3e).putShort((short)3).putShort((short)0xfffe)
            .putShort((short)9).putShort((short)6);
        b.position(40);
        b.putInt(0).putInt(fatCount).putInt(0).putInt(0).putInt(4096).putInt(3).putInt(1)
            .putInt(difatCount==0 ? END : difatStart).putInt(difatCount);
        for (int i=0;i<109;i++) b.putInt(i<fatCount ? fatStart+i : FREE);
        out.write(b.array());
        out.write(directory.array());
        out.write(miniFat.array());
        out.write(mini.array(),0,miniCount*512);
        if (packageCount>0) {
            payload.generate(out);
            out.write(new byte[(int)(packageCount*512L-length)]);
        }
        b.clear();
        for (int i=0;i<128*fatCount;i++) {
            int link;
            if (i<3) link=next(i,3);
            else if (i==3) link=END;
            else if (i<packageStart) link=next(i,packageStart);
            else if (i<fatStart) link=next(i,fatStart);
            else if (i<difatStart) link=FAT;
            else if (i<difatStart+difatCount) link=DIFAT;
            else link=FREE;
            b.putInt(link);
            if (!b.hasRemaining()) { out.write(b.array()); b.clear(); }
        }
        for (int i=0,index=109;i<difatCount;i++) {
            for (int j=0;j<127;j++,index++) b.putInt(index<fatCount ? fatStart+index : FREE);
            b.putInt(next(difatStart+i,difatStart+difatCount));
            out.write(b.array());
            b.clear();
        }
    }
}
