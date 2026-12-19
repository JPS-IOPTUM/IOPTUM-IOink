package uk.co.plainleaf.writer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.Editable;
import android.text.InputType;
import android.text.Spannable;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.BreakIterator;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {
    private static final int PICK_TREE=41;
    private static final int MAX_CHARS=DocumentCodec.MAX_BYTES;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private FolderStorage storage;
    private final ArrayDeque<FolderStorage.Entry> folders=new ArrayDeque<>();
    private LinearLayout page, list;
    private EditText search;
    private FocusEdit editor;
    private TextView status, count;
    private Session session;
    private boolean busy, suppress, dark=true, mono=false, styling=true;
    private int focus=0, fontSize=18, generation=0;
    private String searchTerm="";
    private final Runnable autoSave=()->requestSave(false,null);
    private final Runnable autoDraft=()->persistDraft(false);
    private final Runnable repaint=()->decorate();
    private final Runnable findFiles=()->loadFolder();
    private final ArrayList<Object> ownedSpans=new ArrayList<>();

    private static final class Session {
        final FolderStorage storage;
        final FolderStorage.Entry entry;
        String baseline, saved, text;
        boolean bom, blocked, saving;
        String newline, message="";
        Session(FolderStorage store,FolderStorage.Entry e,DocumentCodec.Document doc) {
            storage=store; entry=e; baseline=doc.hash(); saved=doc.text(); text=doc.text();
            bom=doc.bom(); newline=doc.newline();
        }
        boolean dirty(){return !text.equals(saved);}
        boolean pending(){return dirty()||blocked||saving;}
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("plainleaf",MODE_PRIVATE);
        dark=prefs.getBoolean("dark",true); mono=prefs.getBoolean("mono",false);
        styling=prefs.getBoolean("styling",true); focus=prefs.getInt("focus",0); fontSize=prefs.getInt("font",18);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        String tree=prefs.getString("tree",null);
        if(tree!=null) {
            try {
                Uri u=Uri.parse(tree);
                boolean grant=getContentResolver().getPersistedUriPermissions().stream()
                        .anyMatch(p->p.getUri().equals(u)&&p.isReadPermission()&&p.isWritePermission());
                if(grant) assignTree(u);
            } catch(RuntimeException ignored){}
        }
        showBrowser();
        // Reopen the last document and any private draft after process restart.
        if(storage!=null && prefs.contains("last_id")) {
            String id=prefs.getString("last_id","");
            String name=prefs.getString("last_name","");
            String parent=prefs.getString("last_parent",storage.root());
            String path=prefs.getString("last_path",name);
            if(!id.isEmpty()&&!name.isEmpty()) open(new FolderStorage.Entry(id,name,false,parent,path));
        }
    }
    private int bg(){return dark?Color.BLACK:Color.WHITE;}
    private int fg(){return dark?Color.WHITE:Color.BLACK;}
    private int soft(){return dark?0xffb6b6b6:0xff555555;}
    private int accent(){return dark?0xff81c9a8:0xff176b45;}
    private int panel(){return dark?0xff141414:0xfff0f2f0;}
    private int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int sp,int colour) {
        TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(colour);
        t.setFontFeatureSettings("kern");return t;
    }
    private void pageBase() {
        getWindow().setStatusBarColor(bg());getWindow().setNavigationBarColor(bg());
        getWindow().getDecorView().setSystemUiVisibility(dark?0:
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        page=vertical();page.setBackgroundColor(bg());page.setPadding(dp(12),dp(5),dp(12),dp(5));
        setContentView(page);
    }
    private void addLine(LinearLayout parent) {
        View divider=new View(this);divider.setBackgroundColor(dark?0xff282828:0xffdddddd);
        parent.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private GradientDrawable rounded(int color) {
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));return d;
    }
    private TextView action(String label, Runnable run) {
        TextView b=text(label,14,fg());
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(46));b.setPadding(dp(10),0,dp(10),0);
        b.setBackground(rounded(panel()));b.setClickable(true);b.setFocusable(true);
        b.setContentDescription(label);b.setOnClickListener(v->run.run());
        return b;
    }
    private void addAction(LinearLayout row,String label,Runnable run) {
        TextView b=action(label,run);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);
        p.setMargins(dp(3),0,0,0);row.addView(b,p);
    }
    private void title(LinearLayout row,String label) {
        TextView t=text(label,18,fg());t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        t.setMaxLines(1);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(dp(6),0,dp(6),0);row.addView(t,new LinearLayout.LayoutParams(0,dp(48),1));
        t.setGravity(Gravity.CENTER_VERTICAL);
    }
    private void inform(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private String err(Throwable e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    private void alert(String title,String msg){dialog().setTitle(title).setMessage(msg).setPositiveButton("OK",null).show();}
    private AlertDialog.Builder dialog(){return new AlertDialog.Builder(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);}
    private void hideKeyboard(){View v=getCurrentFocus();if(v!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);}
    private void chooseTree() {
        if(busy)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        startActivityForResult(i,PICK_TREE);
    }
    @Override protected void onActivityResult(int request,int result,Intent intent) {
        super.onActivityResult(request,result,intent);
        if(request!=PICK_TREE||result!=RESULT_OK||intent==null||intent.getData()==null)return;
        try{
            Uri u=intent.getData(); int flags=intent.getFlags()&
                    (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if(flags!=(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
                throw new IOException("The folder needs both read and write access");
            getContentResolver().takePersistableUriPermission(u,flags);
            assignTree(u);
            prefs.edit().putString("tree",u.toString()).remove("last_id").apply();
            searchTerm="";showBrowser();
        }catch(Exception e){alert("Folder not connected",err(e));}
    }
    private void assignTree(Uri u){
        storage=new FolderStorage(getContentResolver(),u);
        folders.clear();folders.add(new FolderStorage.Entry(storage.root(),"Writing folder",true,"",""));
    }
    private void showBrowser() {
        generation++; session=null; editor=null;ownedSpans.clear();status=null;count=null;pageBase();
        LinearLayout top=horizontal();title(top,"Plainleaf");addAction(top,dark?"Light":"Dark",this::toggleTheme);
        addAction(top,"Folder",this::chooseTree);page.addView(top);
        TextView sub=text("Your documents",13,soft());sub.setPadding(dp(6),dp(12),0,dp(9));page.addView(sub);
        if(storage==null){
            TextView t=text("Choose your synchronised writing folder to open Markdown and text files. Plainleaf never uploads them.",16,fg());
            t.setPadding(dp(6),dp(28),dp(6),dp(20));page.addView(t);
            page.addView(action("Choose a folder",this::chooseTree));return;
        }
        LinearLayout nav=horizontal();
        if(folders.size()>1)addAction(nav,"Up",()->{folders.removeLast();searchTerm="";showBrowser();});
        FolderStorage.Entry f=folders.getLast();
        title(nav,f.path().isEmpty()?"Writing folder":f.path());
        addAction(nav,"New",()->newNote());addAction(nav,"Refresh",this::loadFolder);
        page.addView(nav);
        search=new EditText(this);search.setSingleLine(true);search.setTextColor(fg());search.setHintTextColor(soft());
        search.setTextSize(15);search.setHint("Find a document in this folder tree");
        search.setBackground(rounded(panel()));search.setPadding(dp(13),dp(9),dp(13),dp(9));
        search.setText(searchTerm);page.addView(search,new LinearLayout.LayoutParams(-1,dp(48)));
        search.addTextChangedListener(new Watch(){
            public void afterTextChanged(Editable e){searchTerm=e.toString();ui.removeCallbacks(findFiles);ui.postDelayed(findFiles,250);}
        });
        ScrollView scroll=new ScrollView(this);list=vertical();scroll.addView(list);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));loadFolder();
    }
    private void loadFolder() {
        if(session!=null||storage==null||list==null)return;
        int token=++generation;FolderStorage store=storage;FolderStorage.Entry f=folders.getLast();
        String query=searchTerm.trim();
        list.removeAllViews();list.addView(text("Loading documents…",14,soft()));
        io.execute(()->{
            try {
                FolderStorage.SearchResult result=query.isEmpty()?
                        new FolderStorage.SearchResult(store.children(f.id(),f.path()),false):
                        store.search(f.id(),f.path(),query);
                ui.post(()->{
                    if(generation!=token||session!=null)return;
                    list.removeAllViews();
                    if(result.entries().isEmpty())list.addView(text("No matching documents",15,soft()));
                    if(result.limited())list.addView(text("Search limited to 2,500 entries. Open a narrower folder.",13,soft()));
                    for(FolderStorage.Entry e:result.entries()){
                        LinearLayout item=vertical();item.setPadding(dp(8),dp(12),dp(8),dp(12));
                        TextView name=text((e.directory()?"▸  ":"")+e.name(),17,fg());
                        item.addView(name);
                        if(!query.isEmpty())item.addView(text(e.path(),12,soft()));
                        item.setClickable(true);item.setFocusable(true);item.setOnClickListener(v->{
                            if(e.directory()){folders.add(e);searchTerm="";showBrowser();}
                            else open(e);
                        });list.addView(item);addLine(list);
                    }
                });
            }catch(Exception e){ui.post(()->{if(generation==token&&session==null){
                list.removeAllViews();list.addView(text("Cannot read folder: "+err(e),15,soft()));}});}
        });
    }
    private void newNote() {
        if(storage==null||busy)return;
        EditText input=new EditText(this);input.setSingleLine();input.setHint("Document name");input.setText("Untitled.md");
        input.selectAll();
        dialog().setTitle("New document").setView(input).setNegativeButton("Cancel",null)
                .setPositiveButton("Create",(d,w)->{
            String name=input.getText().toString().trim();
            if(!name.contains("."))name+=".md";final String file=name;
            FolderStorage s=storage;FolderStorage.Entry f=folders.getLast();busy=true;
            io.execute(()->{try{
                FolderStorage.Entry e=s.create(f.id(),f.path(),file);
                ui.post(()->{busy=false;if(storage==s)open(e);});
            }catch(Exception e){ui.post(()->{busy=false;alert("Cannot create document",err(e));});}});
        }).show();
    }
    private void open(FolderStorage.Entry entry) {
        if(busy||storage==null)return;
        busy=true;hideKeyboard();ui.removeCallbacks(findFiles);int token=++generation;FolderStorage s=storage;
        io.execute(()->{
            try{
                DocumentCodec.Document doc=DocumentCodec.decode(s.read(entry.id()));
                Session next=new Session(s,entry,doc);
                File draft=draftFile(next);
                if(draft.exists() || new File(draft.getPath()+".bak").exists()){
                    JSONObject o=new JSONObject(new String(new AtomicFile(draft).readFully(),StandardCharsets.UTF_8));
                    String t=o.getString("text");
                    if(!doc.text().equals(t)){
                        next.text=t;next.baseline=o.getString("baseline");
                        next.bom=o.getBoolean("bom");next.newline=o.getString("newline");
                        next.blocked=!doc.hash().equals(next.baseline)||o.optBoolean("blocked",false);
                        next.message=next.blocked?"Recovered draft • source may have changed":"Recovered unsaved draft";
                    }
                }
                ui.post(()->{
                    busy=false;if(generation!=token||storage!=s)return;
                    session=next;
                    prefs.edit().putString("last_id",entry.id()).putString("last_name",entry.name())
                            .putString("last_parent",entry.parentId()).putString("last_path",entry.path()).apply();
                    showEditor(0);
                    if(next.dirty()&&!next.blocked){ui.removeCallbacks(autoSave);ui.postDelayed(autoSave,1000);}
                });
            }catch(Exception e){ui.post(()->{busy=false;prefs.edit().remove("last_id").apply();alert("Cannot open document",err(e));showBrowser();});}
        });
    }
    private void showEditor(int cursor) {
        if(session==null)return;
        pageBase();generation++;ownedSpans.clear();
        LinearLayout top=horizontal();addAction(top,"Back",this::leaveEditor);
        title(top,session.entry.name());addAction(top,"Save",()->requestSave(true,null));addAction(top,"⋮",this::menu);
        page.addView(top);addLine(page);
        editor=new FocusEdit();editor.setBackgroundColor(bg());editor.setTextColor(fg());editor.setHintTextColor(soft());
        editor.setTextSize(fontSize);editor.setTypeface(mono?Typeface.MONOSPACE:Typeface.create("serif",Typeface.NORMAL));
        editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editor.setTypeface(mono?Typeface.MONOSPACE:Typeface.create("serif",Typeface.NORMAL));
        editor.setGravity(Gravity.TOP|Gravity.START);editor.setPadding(dp(10),dp(16),dp(10),dp(16));
        editor.setLineSpacing(dp(4),1.15f);editor.setHorizontallyScrolling(false);
        editor.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(MAX_CHARS)});
        editor.setHighlightColor(dark?0xff355547:0xffbde7d4);
        suppress=true;editor.setText(session.text);editor.setSelection(Math.max(0,Math.min(cursor,editor.length())));suppress=false;
        editor.addTextChangedListener(new Watch(){
            @Override public void afterTextChanged(Editable e){
                if(suppress||session==null)return;
                session.text=e.toString();if(!session.blocked)session.message="";
                updateStatus();queueDecoration();ui.removeCallbacks(autoDraft);ui.postDelayed(autoDraft,250);
                ui.removeCallbacks(autoSave);if(!session.blocked)ui.postDelayed(autoSave,1000);
            }
        });
        page.addView(editor,new LinearLayout.LayoutParams(-1,0,1));
        addLine(page);
        HorizontalScrollView tools=new HorizontalScrollView(this);tools.setHorizontalScrollBarEnabled(false);
        LinearLayout row=horizontal();row.setPadding(0,dp(4),0,dp(4));
        addAction(row,"#",()->insert("# "));addAction(row,"**",()->wrap("**","**"));
        addAction(row,"_",()->wrap("_","_"));addAction(row,"- ",()->insert("- "));
        addAction(row,"[]",()->wrap("[","]"));addAction(row,"[[",()->wrap("[[","]]"));
        addAction(row,"↹",()->insert("    "));addAction(row,"‹",()->moveCursor(-1));addAction(row,"›",()->moveCursor(1));
        addAction(row,"Focus",this::cycleFocus);
        tools.addView(row);page.addView(tools,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout info=horizontal();
        status=text("",12,soft());status.setMaxLines(2);info.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        count=text("",12,soft());count.setPadding(dp(8),0,0,0);info.addView(count);
        page.addView(info);updateStatus();queueDecoration();
        editor.requestFocus();
    }
    private void updateStatus(){
        if(session==null||status==null)return;
        status.setTextColor(session.blocked?0xffffad76:soft());
        String s=session.message;
        if(s.isEmpty())s=busy?"Saving…":session.blocked?"Conflict • draft protected":session.dirty()?"Draft • saving shortly":"Saved locally";
        if(focus!=0)s+=" • "+(focus==1?"Paragraph":"Sentence");
        status.setText(s);
        int words=0;boolean in=false;
        String t=session.text;
        for(int i=0;i<t.length();i++){
            boolean word=!Character.isWhitespace(t.charAt(i));
            if(word&&!in)words++;
            in=word;
        }
        count.setText(words+" words");
    }
    private void insert(String s){if(editor!=null){int a=Math.min(editor.getSelectionStart(),editor.getSelectionEnd());int b=Math.max(editor.getSelectionStart(),editor.getSelectionEnd());if(a<0)return;editor.getText().replace(a,b,s);editor.setSelection(Math.min(a+s.length(),editor.length()));}}
    private void wrap(String left,String right){
        if(editor==null)return;int a=Math.min(editor.getSelectionStart(),editor.getSelectionEnd()),b=Math.max(editor.getSelectionStart(),editor.getSelectionEnd());if(a<0)return;
        String chosen=editor.getText().subSequence(a,b).toString();editor.getText().replace(a,b,left+chosen+right);
        editor.setSelection(Math.min(a+left.length(),editor.length()),Math.min(a+left.length()+chosen.length(),editor.length()));
    }
    private void moveCursor(int direction){
        if(editor!=null){int pos=editor.getSelectionEnd();if(pos<0)return;
            int target=pos;
            try { target=Character.offsetByCodePoints(editor.getText(),pos,direction); } catch(IndexOutOfBoundsException ignored){}
            editor.setSelection(target);
        }
    }
    private void toggleTheme(){
        dark=!dark;prefs.edit().putBoolean("dark",dark).apply();
        if(session!=null){int cursor=editor.getSelectionEnd();showEditor(cursor);}else showBrowser();
    }
    private void cycleFocus(){focus=(focus+1)%3;prefs.edit().putInt("focus",focus).apply();updateStatus();queueDecoration();}
    private void menu(){
        String[] names={dark?"Switch to light mode":"Switch to black mode",mono?"Use serif type":"Use monospaced type",
                "Text size",styling?"Disable Markdown styling":"Enable Markdown styling",
                "Focus: "+new String[]{"off","paragraph","sentence"}[focus],"Save draft as new file",
                "Export pre-save backup","Reload from folder"};
        dialog().setTitle("Editor settings").setItems(names,(d,w)->{
            switch(w){
                case 0->toggleTheme();
                case 1->{mono=!mono;prefs.edit().putBoolean("mono",mono).apply();showEditor(editor.getSelectionEnd());}
                case 2->fontDialog();
                case 3->{styling=!styling;prefs.edit().putBoolean("styling",styling).apply();queueDecoration();}
                case 4->cycleFocus();
                case 5->copyDraft(false);
                case 6->copyDraft(true);
                case 7->reload();
            }
        }).show();
    }
    private void fontDialog(){
        String[] sizes={"16","18","20","22","24","28"};
        dialog().setTitle("Text size").setItems(sizes,(d,w)->{
            fontSize=Integer.parseInt(sizes[w]);prefs.edit().putInt("font",fontSize).apply();editor.setTextSize(fontSize);
        }).show();
    }
    private void queueDecoration(){ui.removeCallbacks(repaint);ui.postDelayed(repaint,100);}
    private void decorate(){
        if(editor==null||session==null)return;
        Editable e=editor.getText();for(Object span:ownedSpans)e.removeSpan(span);ownedSpans.clear();
        String s=e.toString();
        // Only visual spans: raw Markdown characters remain exactly where typed.
        if(styling&&s.length()<120000){
            styled(e,s,Pattern.compile("(?m)^#{1,6} [^\\n]*"),Typeface.BOLD);
            styled(e,s,Pattern.compile("\\*\\*[^*\\n]+\\*\\*|__[^_\\n]+__"),Typeface.BOLD);
            styled(e,s,Pattern.compile("(?<!\\*)\\*[^*\\n]+\\*(?!\\*)|(?<!_)_[^_\\n]+_(?!_)"),Typeface.ITALIC);
        }
        if(focus!=0&&!s.isEmpty()){
            int p=Math.max(0,Math.min(editor.getSelectionEnd(),s.length()));
            int a=0,b=s.length();
            if(focus==1){
                a=s.lastIndexOf("\n\n",Math.max(-1,p-1));a=a<0?0:a+2;
                int next=s.indexOf("\n\n",p);b=next<0?s.length():next;
            }else{
                BreakIterator it=BreakIterator.getSentenceInstance(Locale.UK);it.setText(s);
                if(p==s.length()&&p>0)p--;
                a=it.preceding(Math.min(p+1,s.length()));if(a==BreakIterator.DONE)a=0;
                b=it.following(p);if(b==BreakIterator.DONE)b=s.length();
            }
            // Off-focus text is intentionally grey only when focus is enabled.
            int dim=dark?0xff888888:0xff8a8a8a;
            setSpan(e,new ForegroundColorSpan(dim),0,a);setSpan(e,new ForegroundColorSpan(dim),b,s.length());
        }
    }
    private void styled(Editable e,String s,Pattern pattern,int style){
        Matcher m=pattern.matcher(s);int n=0;while(m.find()&&n++<2000)setSpan(e,new StyleSpan(style),m.start(),m.end());
    }
    private void setSpan(Editable e,Object span,int a,int b){
        if(a>=0&&a<b&&b<=e.length()){e.setSpan(span,a,b,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);ownedSpans.add(span);}
    }
    private class FocusEdit extends EditText{
        FocusEdit(){super(MainActivity.this);}
        @Override protected void onSelectionChanged(int a,int b){super.onSelectionChanged(a,b);if(!suppress&&focus!=0)queueDecoration();}
    }
    private abstract static class Watch implements TextWatcher{
        public void beforeTextChanged(CharSequence s,int start,int count,int after){}
        public void onTextChanged(CharSequence s,int start,int before,int count){}
    }
    private File draftFile(Session s){return new File(getFilesDir(),"drafts/"+FolderStorage.key(s.storage.tree,s.entry.id())+".json");}
    private File backupFile(Session s){return new File(getFilesDir(),"backups/"+FolderStorage.key(s.storage.tree,s.entry.id())+".bak");}
    private boolean persistDraft(boolean report) {
        Session s=session;if(s==null)return true;
        try{
            File f=draftFile(s);
            if(!s.pending()){new AtomicFile(f).delete();return true;}
            JSONObject o=new JSONObject();o.put("text",s.text);o.put("baseline",s.baseline);
            o.put("bom",s.bom);o.put("newline",s.newline);o.put("blocked",s.blocked);
            FolderStorage.atomicWrite(f,o.toString().getBytes(StandardCharsets.UTF_8));return true;
        }catch(Exception ex){s.message="Private draft could not be saved";updateStatus();if(report)alert("Draft not protected",err(ex));return false;}
    }
    private void requestSave(boolean manual,Runnable after) {
        Session s=session;
        if(s==null)return;
        ui.removeCallbacks(autoSave);ui.removeCallbacks(autoDraft);
        if(busy){if(manual)inform("Please wait for the current file operation");return;}
        if(!s.pending()){if(after!=null)after.run();else if(manual)inform("Already saved locally");return;}
        if(!persistDraft(true))return;
        if(s.blocked){
            if(manual)dialog().setTitle("Original protected")
                    .setMessage("The source file may have changed or a save failed. Save your draft as a separate file, or reload the original after reviewing the changes.")
                    .setPositiveButton("Save separate copy",(d,w)->copyDraft(false)).setNegativeButton("Cancel",null).show();
            return;
        }
        String snapshot=s.text;String expected=s.baseline;String newline=s.newline;boolean bom=s.bom;
        busy=true;s.saving=true;s.message="Saving locally…";updateStatus();
        io.execute(()->{
            try{
                byte[] latest=s.storage.read(s.entry.id());
                if(!DocumentCodec.unchanged(expected,latest))throw new IOException("Source changed since opening");
                byte[] output=DocumentCodec.encode(snapshot,bom,newline);
                // Keep the previous verified source in app-private storage before opening rwt.
                FolderStorage.atomicWrite(backupFile(s),latest);
                // Check again immediately before writing: no SAF compare-and-swap exists.
                if(!DocumentCodec.unchanged(expected,s.storage.read(s.entry.id())))throw new IOException("Source changed while preparing save");
                s.storage.writeVerified(s.entry.id(),output);
                String newHash=DocumentCodec.hash(output);
                ui.post(()->{
                    busy=false;if(session!=s)return;
                    s.saving=false;s.baseline=newHash;s.saved=snapshot;s.message="";s.blocked=false;
                    persistDraft(false);updateStatus();
                    if(s.dirty()){ui.removeCallbacks(autoSave);ui.postDelayed(autoSave,750);if(after!=null)inform("More edits remain; waiting for autosave");}
                    else if(after!=null)after.run();
                });
            }catch(Exception ex){ui.post(()->{
                busy=false;if(session!=s)return;s.saving=false;s.blocked=true;s.message="Save stopped • "+err(ex);
                persistDraft(false);updateStatus();if(manual)alert("Save stopped",err(ex)+". Your draft has been retained. Use Save draft as new file in the editor menu.");
            });}
        });
    }
    private String parentPath(FolderStorage.Entry e){
        int slash=e.path().lastIndexOf('/');
        return slash<0?"":e.path().substring(0,slash+1);
    }
    private void copyDraft(boolean backup){
        Session s=session;if(s==null||busy)return;
        if(!backup&&!persistDraft(true))return;
        File prior=backupFile(s);
        if(backup&&!prior.exists()){inform("No pre-save backup yet");return;}
        String stem=s.entry.name();
        int index=stem.lastIndexOf('.');
        String suffix=index<0?".md":stem.substring(index);
        stem=index<0?stem:stem.substring(0,index);
        String stamp=new SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.ROOT).format(new Date());
        String name=stem+(backup?"-backup-":"-draft-")+stamp+suffix;
        String draftText=s.text;busy=true;updateStatus();
        io.execute(()->{try{
            byte[] raw=backup?new AtomicFile(prior).readFully():DocumentCodec.encode(draftText,s.bom,s.newline);
            FolderStorage.Entry e=s.storage.create(s.entry.parentId(),parentPath(s.entry),name);
            s.storage.writeVerified(e.id(),raw);
            ui.post(()->{busy=false;if(session==s){s.message="Copy saved: "+e.name();updateStatus();inform("Verified copy saved to the same folder. Original and draft retained.");}});
        }catch(Exception ex){ui.post(()->{busy=false;updateStatus();alert("Copy could not be saved",err(ex)+". Original draft retained.");});}});
    }
    private void reload(){
        Session s=session;if(s==null||busy)return;
        if(!s.pending()){session=null;open(s.entry);return;}
        dialog().setTitle("Discard the private draft?")
                .setMessage("Reloading replaces the editor text with the version in the selected folder. Save a separate copy first if you want to retain your changes.")
                .setNegativeButton("Cancel",null).setPositiveButton("Discard and reload",(d,w)->{
            ui.removeCallbacks(autoSave);ui.removeCallbacks(autoDraft);
            new AtomicFile(draftFile(s)).delete();session=null;open(s.entry);
        }).show();
    }
    private void leaveEditor(){
        if(session==null)return;
        if(busy){inform("Please wait for the current file operation");return;}
        ui.removeCallbacks(autoSave);ui.removeCallbacks(autoDraft);
        Session s=session;
        if(!s.pending()){finishEditor();return;}
        if(!persistDraft(true))return;
        AlertDialog.Builder b=dialog().setTitle("Leave document?")
                .setMessage("Your unfinished draft is stored on this phone. It will be recovered when the document is reopened.")
                .setNeutralButton("Cancel",null).setNegativeButton("Keep draft", (d,w)->finishEditor());
        if(!s.blocked)b.setPositiveButton("Save and leave",(d,w)->requestSave(true,this::finishEditor));
        b.show();
    }
    private void finishEditor(){
        hideKeyboard();ui.removeCallbacks(autoSave);ui.removeCallbacks(autoDraft);ui.removeCallbacks(repaint);
        prefs.edit().remove("last_id").apply();session=null;showBrowser();
    }
    @Override public void onBackPressed(){
        if(session!=null){leaveEditor();return;}
        if(busy){inform("Please wait");return;}
        if(folders.size()>1){folders.removeLast();searchTerm="";showBrowser();return;}super.onBackPressed();
    }
    @Override protected void onPause(){
        if(session!=null){persistDraft(false);ui.removeCallbacks(autoSave);}
        super.onPause();
    }
    @Override protected void onResume(){
        super.onResume();if(session!=null&&session.dirty()&&!session.blocked&&!busy){ui.removeCallbacks(autoSave);ui.postDelayed(autoSave,1000);}
    }
    @Override protected void onDestroy(){
        ui.removeCallbacksAndMessages(null);io.shutdown();super.onDestroy();
    }
}
