package fr.mangavoice.app;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class Library {
  static final class Line {
    final String speaker, text, emotion; final int page;
    Line(String s,String t,String e,int p){speaker=s;text=t;emotion=e;page=p;}
  }
  static File root(Context c){File f=new File(c.getFilesDir(),"chapters");f.mkdirs();return f;}
  static void save(Context c,String id,String name,List<Line> lines) throws Exception {
    JSONArray arr=new JSONArray(); for(Line l:lines)arr.put(new JSONObject().put("speaker",l.speaker).put("text",l.text).put("emotion",l.emotion).put("page",l.page));
    File file=new File(root(c),id+".json"), tmp=new File(root(c),id+".tmp");
    try(FileOutputStream s=new FileOutputStream(tmp)){s.write(new JSONObject().put("name",name).put("lines",arr).toString().getBytes(StandardCharsets.UTF_8));}
    if(!tmp.renameTo(file))throw new IOException("Impossible d'enregistrer le chapitre");
  }
  static JSONObject read(Context c,String id) throws Exception {
    if(!id.matches("[a-zA-Z0-9-]+"))throw new IOException("Identifiant invalide");
    try(FileInputStream s=new FileInputStream(new File(root(c),id+".json"))){ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=s.read(b))!=-1)o.write(b,0,n);return new JSONObject(o.toString("UTF-8"));}
  }
  static List<Line> lines(JSONObject o) throws JSONException {
    List<Line> a=new ArrayList<>(); JSONArray ar=o.getJSONArray("lines");for(int i=0;i<ar.length();i++){JSONObject j=ar.getJSONObject(i);a.add(new Line(j.optString("speaker","Narrateur"),j.getString("text"),j.optString("emotion","neutre"),j.optInt("page",1)));}return a;
  }
}
