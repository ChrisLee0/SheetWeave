package io.github.chrislee0.sheetweave;

import java.io.*;
import java.net.URI;
import java.util.zip.*;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Hyperlinks follow sheet data. Keep a compact per-sheet log, never the cell objects. */
final class NativeLinks implements Closeable {
    static final int LIMIT=65530;
    private static final class Buffer extends ByteArrayOutputStream {
        InputStream read() { return new ByteArrayInputStream(buf,0,count); }
    }
    private final Buffer buffer=new Buffer();
    private final DataOutputStream entries=new DataOutputStream(new DeflaterOutputStream(buffer));
    private int count;
    boolean external;

    static String target(String address) {
        check(address!=null && !address.isEmpty() && address.length()<=2083,"Invalid hyperlink length");
        Biff12.validate(address);
        if (address.startsWith("#")) {
            String location=address.substring(1);
            int split=location.lastIndexOf('!');
            String cell=location.substring(split+1);
            check(cell.matches("(?i)\\$?[a-z]{1,3}\\$?[1-9][0-9]{0,6}"),"Expected an internal A1 cell address");
            WorkbookWriter.Range.parse(cell.replace("$",""));
            if (split>=0) {
                String name=location.substring(0,split);
                if (name.startsWith("'") && name.endsWith("'") && name.length()>=2)
                    name=name.substring(1,name.length()-1).replace("''","'");
                check(!name.isEmpty() && name.length()<=31 && name.chars().noneMatch(c->"[]:*?/\\\r\n\t".indexOf(c)>=0),
                    "Invalid internal link sheet");
                return "#'"+name.replace("'","''")+"'!"+cell;
            }
            return address;
        }
        URI uri;
        try { uri=URI.create(address); }
        catch (IllegalArgumentException e) { throw new SheetWeaveException("Malformed hyperlink URI"); }
        String scheme=uri.getScheme();
        boolean web="https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
        check((web && uri.getHost()!=null && uri.getRawUserInfo()==null)
            || ("mailto".equalsIgnoreCase(scheme) && uri.isOpaque()),"Expected HTTP(S), mailto or #Sheet!A1");
        return address;
    }

    void add(int row,int col,String address) {
        try {
            entries.writeInt(row);
            entries.writeShort(col);
            entries.writeUTF(address);
            external |= !address.startsWith("#");
            count++;
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    void checkRoom() { check(count<LIMIT,"Excel allows at most 65,530 native hyperlinks per sheet"); }

    interface Visitor {
        void visit(int row,int col,String rel,String url,String location);
    }

    void replay(Visitor visitor) {
        close();
        try (DataInputStream input=new DataInputStream(new BufferedInputStream(new InflaterInputStream(buffer.read())))) {
            for (int i=1;i<=count;i++) {
                int row=input.readInt(), col=input.readUnsignedShort();
                String address=input.readUTF();
                int hash=address.indexOf('#');
                String url=hash<0 ? address : address.substring(0,hash);
                visitor.visit(row,col,url.isEmpty() ? "" : "rId"+i,url,hash<0 ? "" : address.substring(hash+1));
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    @Override public void close() {
        try { entries.close(); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
