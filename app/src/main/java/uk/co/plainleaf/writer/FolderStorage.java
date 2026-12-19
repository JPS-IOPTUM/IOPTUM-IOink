package uk.co.plainleaf.writer;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayDeque;

final class FolderStorage {
    record Entry(String id, String name, boolean directory, String parentId, String path) {}
    record SearchResult(List<Entry> entries, boolean limited) {}
    static final int MAX_SEARCH = 2500;
    final ContentResolver resolver;
    final Uri tree;

    FolderStorage(ContentResolver resolver, Uri tree) {
        this.resolver=resolver; this.tree=tree;
    }
    Uri uri(String id) { return DocumentsContract.buildDocumentUriUsingTree(tree,id); }
    String root() { return DocumentsContract.getTreeDocumentId(tree); }

    List<Entry> children(String id, String path) throws IOException {
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        List<Entry> entries=new ArrayList<>();
        String[] projection={DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE};
        try(Cursor c=resolver.query(children,projection,null,null,null)) {
            if(c==null) throw new IOException("Cannot list this folder");
            while(c.moveToNext()) {
                String child=c.getString(0), name=c.getString(1), mime=c.getString(2);
                if(child==null || name==null || name.startsWith(".")) continue;
                boolean dir=DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                if(dir || DocumentCodec.isTextName(name)) entries.add(new Entry(child,name,dir,id,path+name+(dir?"/":"")));
            }
        }
        entries.sort(Comparator.comparing((Entry e)->!e.directory()).thenComparing(Entry::name,String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    SearchResult search(String start, String path, String query) throws IOException {
        var results=new ArrayList<Entry>();
        var pending=new ArrayDeque<Entry>();
        Set<String> seen=new HashSet<>();
        pending.add(new Entry(start,"",true,"",path));
        int count=0;
        String q=query.toLowerCase(Locale.ROOT);
        while(!pending.isEmpty()) {
            Entry dir=pending.removeFirst();
            if(!seen.add(dir.id())) continue;
            for(Entry e:children(dir.id(),dir.path())) {
                count++;
                if(count>MAX_SEARCH) return new SearchResult(results,true);
                if(e.directory()) pending.add(e);
                else if(e.name().toLowerCase(Locale.ROOT).contains(q) ||
                        e.path().toLowerCase(Locale.ROOT).contains(q)) results.add(e);
            }
        }
        return new SearchResult(results,false);
    }

    byte[] read(String id) throws IOException {
        return DocumentCodec.read(resolver.openInputStream(uri(id)));
    }

    void writeVerified(String id, byte[] bytes) throws IOException {
        ParcelFileDescriptor fd=resolver.openFileDescriptor(uri(id),"rwt");
        if(fd==null) throw new IOException("Cannot open file for writing");
        try(ParcelFileDescriptor.AutoCloseOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(fd)) {
            out.write(bytes); out.flush();
            // Some providers expose pipes, for which sync may be unsupported.
            // Only the post-close read-back is definitive for the provider.
            try { out.getFD().sync(); } catch(java.io.SyncFailedException ignored) {}
        }
        if(!DocumentCodec.hash(bytes).equals(DocumentCodec.hash(read(id))))
            throw new IOException("The saved bytes did not match the write");
    }

    Entry create(String parent, String parentPath, String name) throws IOException {
        if(name.isBlank() || name.startsWith(".") || name.contains("/") || name.contains("\\") || !DocumentCodec.isTextName(name))
            throw new IOException("Choose a plain filename ending in .md or .txt");
        for(Entry e:children(parent,parentPath))
            if(e.name().equalsIgnoreCase(name)) throw new IOException("A file or folder with that name already exists");
        String lower=name.toLowerCase(Locale.ROOT);
        String mime=(lower.endsWith(".md")||lower.endsWith(".markdown")||lower.endsWith(".mdown"))
                ?"text/markdown":"text/plain";
        Uri u=DocumentsContract.createDocument(resolver,uri(parent),mime,name);
        if(u==null) throw new IOException("The folder could not create a file");
        String id=DocumentsContract.getDocumentId(u);
        // Use the provider's actual name, which may have a suffix.
        for(Entry e:children(parent,parentPath)) if(e.id().equals(id)) return e;
        throw new IOException("The new file could not be located; check the folder before retrying");
    }

    static void atomicWrite(File file, byte[] bytes) throws IOException {
        File parent=file.getParentFile();
        if(!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create recovery directory");
        AtomicFile atomic=new AtomicFile(file);
        FileOutputStream out=null;
        try {
            out=atomic.startWrite(); out.write(bytes); atomic.finishWrite(out);
        } catch(IOException e) {
            if(out!=null) atomic.failWrite(out);
            throw e;
        }
    }

    static String key(Uri tree,String id) {
        return DocumentCodec.hash((tree.toString()+"\n"+id).getBytes(StandardCharsets.UTF_8));
    }
}
