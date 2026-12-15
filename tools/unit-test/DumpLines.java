package com.iorzn.kanban;
import org.json.*;
/** Prints the bundled lines of each character as library lines files (for seeding the server manifest). */
public class DumpLines {
  public static void main(String[] a) throws Exception {
    JSONObject all = new JSONObject();
    for (Chars.Ch c : Chars.ALL) {
      JSONArray ls = new JSONArray(); for (Chars.Line l : c.lines) ls.put(new JSONObject().put("face", l.face).put("mood", l.mood).put("text", l.text));
      JSONObject meta = new JSONObject().put("id", c.id).put("name", c.name).put("tag", c.tag).put("bodies", c.bodies).put("turns", c.turns).put("faces", c.faces).put("faceNames", new JSONArray(c.faceNames));
      all.put(c.id, new JSONObject().put("meta", meta).put("lines", ls).put("q", new JSONArray(c.q)));
    }
    System.out.println(all.toString());
  }
}
