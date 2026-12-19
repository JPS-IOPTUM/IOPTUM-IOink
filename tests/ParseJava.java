import javax.tools.*;
import com.sun.source.util.JavacTask;
import java.util.List;
import java.io.File;
public class ParseJava {
    public static void main(String[] args) throws Exception {
        JavaCompiler compiler=ToolProvider.getSystemJavaCompiler();
        if(compiler==null)throw new IllegalStateException("Java compiler unavailable");
        DiagnosticCollector<JavaFileObject> diagnostics=new DiagnosticCollector<>();
        try(StandardJavaFileManager manager=compiler.getStandardFileManager(diagnostics,null,null)){
            var files=manager.getJavaFileObjectsFromStrings(List.of(args));
            var task=(JavacTask)compiler.getTask(null,manager,diagnostics,List.of("-proc:none","-source","17"),null,files);
            for(var t:task.parse())System.out.println("Parsed "+t.getSourceFile().getName());
            boolean bad=false;
            for(var d:diagnostics.getDiagnostics()){
                System.out.println(d);
                if(d.getKind()==Diagnostic.Kind.ERROR)bad=true;
            }
            if(bad)System.exit(1);
        }
        System.out.println("Java syntax parse PASS (Android API types not checked)");
    }
}
