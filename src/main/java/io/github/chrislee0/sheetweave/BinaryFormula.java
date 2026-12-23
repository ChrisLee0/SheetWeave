package io.github.chrislee0.sheetweave;

import java.util.Locale;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Small MS-XLSB CellParsedFormula compiler. Unsupported tokens never fall back to plain text. */
final class BinaryFormula {
    private final String text;
    private int pos;
    private Range origin;

    /** CF and DV expressions store relative coordinates as offsets from the target. */
    static Biff12 rule(String expression,Range origin) {
        BinaryFormula parser=new BinaryFormula(expression);
        parser.origin=origin;
        parser.expression(1,0);
        parser.require(parser.peek()==0 && parser.tokens.size()<=16384);
        return parser.tokens;
    }

    private final Biff12 tokens=new Biff12();

    private BinaryFormula(String expression) { text=expression; }

    static Biff12 encode(Formula formula) {
        BinaryFormula parser=new BinaryFormula(formula.expression);
        parser.expression(1,0);
        parser.require(parser.peek()==0);
        Biff12 tokens=parser.tokens;
        check(tokens.size()<=16384,"XLSB token stream too long");
        Object result=formula.cached;
        Biff12 body=new Biff12();
        if (result instanceof String) body.string((String)result);
        else if (result instanceof Boolean) body.u8((Boolean)result ? 1 : 0);
        else body.real(result==null ? 0 : ((Number)result).doubleValue());
        body.u16(2).u32(tokens.size()); // fAlwaysCalc
        body.take(tokens);
        return body.u32(0);
    }

    private void require(boolean valid) {
        if (!valid) throw new SheetWeaveException("Unsupported or invalid XLSB formula at offset "+pos);
    }

    private char peek() {
        while (pos<text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
        return pos==text.length() ? 0 : text.charAt(pos);
    }

    private boolean take(char ch) {
        if (peek()!=ch) return false;
        pos++;
        return true;
    }

    private void expression(int minimum,int depth) {
        check(depth<64,"XLSB formula nesting limit exceeded");
        atom(depth);
        while (take('%')) tokens.u8(0x14);
        while (true) {
            char ch=peek();
            int priority, opcode, length=1;
            switch (ch) {
                case '=': priority=1; opcode=0x0b; break;
                case '<':
                    priority=1;
                    if (text.startsWith("<=",pos)) { opcode=0x0a; length=2; }
                    else if (text.startsWith("<>",pos)) { opcode=0x0e; length=2; }
                    else opcode=0x09;
                    break;
                case '>':
                    priority=1;
                    if (text.startsWith(">=",pos)) { opcode=0x0c; length=2; }
                    else opcode=0x0d;
                    break;
                case '&': priority=2; opcode=8; break;
                case '+': priority=3; opcode=3; break;
                case '-': priority=3; opcode=4; break;
                case '*': priority=4; opcode=5; break;
                case '/': priority=4; opcode=6; break;
                case '^': priority=5; opcode=7; break;
                default: return;
            }
            if (priority<minimum) return;
            pos+=length;
            expression(priority+1,depth+1);
            tokens.u8(opcode);
        }
    }

    private void atom(int depth) {
        char ch=peek();
        if (ch=='+' || ch=='-') {
            pos++;
            expression(6,depth+1);
            tokens.u8(ch=='+' ? 0x12 : 0x13);
        } else if (take('(')) {
            expression(1,depth+1);
            require(take(')'));
            tokens.u8(0x15);
        } else if (take('"')) {
            StringBuilder literal=new StringBuilder();
            while (true) {
                require(pos<text.length());
                char c=text.charAt(pos++);
                if (c=='"') {
                    if (pos==text.length() || text.charAt(pos)!='"') break;
                    pos++;
                }
                literal.append(c);
            }
            require(literal.length()<=255);
            tokens.u8(0x17).u16(literal.length());
            for (int i=0;i<literal.length();i++) tokens.u16(literal.charAt(i));
        } else if (digit(ch) || ch=='.') {
            int start=pos;
            digits();
            if (pos<text.length() && text.charAt(pos)=='.') { pos++; digits(); }
            if (pos<text.length() && "Ee".indexOf(text.charAt(pos))>=0) {
                pos++;
                if (pos<text.length() && "+-".indexOf(text.charAt(pos))>=0) pos++;
                digits();
            }
            double value;
            try { value=Double.parseDouble(text.substring(start,pos)); }
            catch (NumberFormatException e) { throw new SheetWeaveException("Invalid formula number"); }
            require(Double.isFinite(value));
            if (value<=65535 && value==(int)value) tokens.u8(0x1e).u16((int)value);
            else tokens.u8(0x1f).real(value);
        } else {
            int start=pos;
            while (pos<text.length() && Character.isLetter(text.charAt(pos))) pos++;
            String word=text.substring(start,pos).toUpperCase(Locale.ROOT);
            if (take('(')) function(word,depth);
            else if ("TRUE".equals(word) || "FALSE".equals(word)) tokens.u8(0x1d).u8("TRUE".equals(word)?1:0);
            else {
                pos=start;
                int[] a=reference();
                if (take(':')) {
                    int[] b=reference();
                    require(a[0]<=b[0] && (a[1]&16383)<=(b[1]&16383));
                    tokens.u8(origin==null ? 0x25 : 0x2d).u32(row(a)).u32(row(b)).u16(col(a)).u16(col(b));
                } else tokens.u8(origin==null ? 0x44 : 0x4c).u32(row(a)).u16(col(a));
            }
        }
    }

    private static boolean digit(char c) { return c>='0' && c<='9'; }
    private void digits() { while (pos<text.length() && digit(text.charAt(pos))) pos++; }

    private int row(int[] ref) {
        return origin!=null && (ref[1]&0x8000)!=0 ? (ref[0]-origin.top)&0xfffff : ref[0];
    }

    private int col(int[] ref) {
        if (origin==null || (ref[1]&0x4000)==0) return ref[1];
        return (ref[1]&0xc000) | ((ref[1]-origin.left)&0x3fff);
    }

    private int[] reference() {
        boolean absoluteCol=take('$');
        int col=0,row=0;
        while (pos<text.length()) {
            char c=Character.toUpperCase(text.charAt(pos));
            if (c<'A' || c>'Z') break;
            col=col*26+c-'A'+1;
            require(col<=TableLayout.MAX_COLUMNS);
            pos++;
        }
        boolean absoluteRow=take('$');
        while (pos<text.length() && digit(text.charAt(pos))) {
            row=row*10+text.charAt(pos++)-'0';
            require(row<=TableLayout.MAX_ROWS);
        }
        require(row>0 && col>0);
        return new int[]{row-1,(col-1)|(absoluteCol?0:0x4000)|(absoluteRow?0:0x8000)};
    }

    private void function(String name,int depth) {
        int id, fixed=0, min=1, max=255;
        switch (name) {
            case "COUNT": id=0; break;
            case "IF": id=1; min=2; max=3; break;
            case "SUM": id=4; break;
            case "AVERAGE": id=5; break;
            case "MIN": id=6; break;
            case "MAX": id=7; break;
            case "ABS": id=24; fixed=1; break;
            case "ROUND": id=27; fixed=2; break;
            case "AND": id=36; break;
            case "OR": id=37; break;
            case "NOT": id=38; fixed=1; break;
            case "HYPERLINK": id=359; max=2; break;
            default: throw new SheetWeaveException("Unsupported XLSB function: "+name);
        }
        int count=0;
        do { expression(1,depth+1); count++; } while (take(','));
        require(take(')'));
        require(count>=min && count<=max && (fixed==0 || count==fixed));
        if (fixed==0) tokens.u8(0x42).u8(count).u16(id);
        else tokens.u8(0x41).u16(id);
    }
}
