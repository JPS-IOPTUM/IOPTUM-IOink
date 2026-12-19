import uk.co.plainleaf.writer.DocumentCodec;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.io.ByteArrayInputStream;
import java.io.IOException;

public class CodecTest {
    static int checks=0;
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PASS: "+name);
        checks++;
    }
    public static void main(String[] args) throws Exception {
        for(String nl:new String[]{"\n","\r\n","\r"}) for(boolean bom:new boolean[]{false,true}) {
            String text="# A heading\nGreek α and emoji 📝\n";
            byte[] raw=DocumentCodec.encode(text,bom,nl);
            var parsed=DocumentCodec.decode(raw);
            check(parsed.text().equals(text)&&parsed.bom()==bom&&parsed.newline().equals(nl)
                    && Arrays.equals(raw,DocumentCodec.encode(parsed.text(),parsed.bom(),parsed.newline())),
                    "UTF-8 round trip "+nl.replace("\r","CR").replace("\n","LF")+", BOM="+bom);
        }
        byte[] a="abc".getBytes(StandardCharsets.UTF_8);
        check(DocumentCodec.hash(a).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"), "SHA-256 reference");
        check(DocumentCodec.unchanged(DocumentCodec.hash(a),a),"Unchanged detected");
        check(!DocumentCodec.unchanged(DocumentCodec.hash(a),new byte[]{1}),"External change detected");
        check(DocumentCodec.decode(new byte[0]).text().isEmpty(),"Empty document");
        check(DocumentCodec.isTextName("Note.MD")&&!DocumentCodec.isTextName("photo.jpg"),"File extension filter");
        boolean mixed=false;
        try { DocumentCodec.decode("a\r\nb\n".getBytes(StandardCharsets.UTF_8)); } catch(IOException e) { mixed=true; }
        check(mixed,"Mixed newline refusal");
        boolean invalid=false;
        try { DocumentCodec.decode(new byte[]{(byte)0xc3,0x28}); } catch(IOException e) { invalid=true; }
        check(invalid,"Invalid UTF-8 refusal");
        boolean oversized=false;
        try { DocumentCodec.read(new ByteArrayInputStream(new byte[DocumentCodec.MAX_BYTES+1])); } catch(IOException e) { oversized=true; }
        check(oversized,"Oversize refusal");
        System.out.println(checks+" checks passed.");
    }
}
