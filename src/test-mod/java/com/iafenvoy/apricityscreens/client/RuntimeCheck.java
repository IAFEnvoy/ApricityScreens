package com.iafenvoy.apricityscreens.client;

import com.google.gson.*;
import com.iafenvoy.apricityscreens.api.*;
import com.iafenvoy.apricityscreens.resource.PackLinks;
import com.iafenvoy.apricityscreens.runtime.action.ActionQueue;
import com.iafenvoy.apricityscreens.runtime.value.PageValues;
import com.iafenvoy.apricityscreens.runtime.value.Requirements;
import com.iafenvoy.apricityscreens.screen.widget.InputPolicyChecks;
import net.minecraft.resources.Identifier;

import java.util.*;
public final class RuntimeCheck {
 static int assertions=0;
 static void check(boolean value) { assertions++; if (!value) throw new AssertionError("test "+assertions); }
 static void main(String[] args) throws Exception {
   InputPolicyChecks.main(args);
   NavigationChecks.run();
   check(PackLinks.action("screen:example:credits").equals("open_screen(example:credits)"));
   check(PackLinks.action("#credits").equals("scroll_element(credits)"));
   check(PackLinks.action("action:back").equals("back()"));
   check(PackLinks.action("https://example.org/").equals("open_url(https://example.org/)"));
   PageDiagnostics.validate("<body><button data-click='back()'>x</button></body>");
   boolean invalid = false;
   try { PageDiagnostics.validate("<body><button data-click='?'>x</button></body>"); }
   catch (IllegalArgumentException expected) { invalid = expected.getMessage().contains("data-click"); }
   check(invalid);
   boolean unknown = false;
   try { PageDiagnostics.validate("<body><button data-click='missing()'>x</button></body>"); }
   catch (IllegalArgumentException expected) { unknown = expected.getMessage().contains("missing"); }
   check(unknown);
   ValueChecks.run();
   Map<String,String> vars=new HashMap<>(); vars.put("page","3");
   Map<String,String> session=new HashMap<>();
   PageValues data=new PageValues(null,null,Identifier.parse("a:page"),vars,session);
   PageValues other=new PageValues(null,null,Identifier.parse("b:page"),new HashMap<>(), session);
   Requirements r=new Requirements(data::read,()->data.context(false));
   check(r.allowed("var:page=3")); check(r.allowed("!var:hidden")); check(!r.allowed("var:page<2"));
   check(r.allowed("{\"and\":[\"var:page>2\",{\"not\":\"var:page>4\"},{\"or\":[\"var:page=3\",\"var:page=4\"]}]}"));
   check(r.allowed("{\"bind\":\"var:missing\",\"default\":\"on\",\"value\":\"on\"}"));
   check(data.change("add","page,1")); check(r.allowed("var:page=4"));
   check(data.change("multiply","page,2")); check(r.allowed("var:page=8"));
   check(data.change("toggle","session:fav")); check(r.allowed("session:fav"));
   check(other.read("session:fav").isEmpty()); check(!data.change("set","../secret,hello"));
   check(!data.change("set","pref:../../secret,hello")); check(!data.change("set","__mounted,hello"));
   check(!data.change("set","x,"+"a".repeat(1025))); check(!data.change("set","other:secret,1"));
   check(!data.change("add","page,Infinity")); data.reset();check(r.allowed("var:page=3"));
   data.scroll("foo",1d);check(r.allowed("bottom:foo")); check(r.allowed("scroll:foo>=1"));
   PageExtensions.condition(Identifier.parse("a:check"), (context,value)->context.variables().get("page").equals(value));
   check(r.allowed("{\"test\":\"a:check\",\"value\":3}"));
     Identifier key=Identifier.parse("a:live"); ScreenBindings.register(key,ScreenBindings.Refresh.EVENT,s->new JsonPrimitive("0"));
   data.tick(1);check(data.read("a:live").equals("0")); ScreenBindings.publish(key,new JsonPrimitive("1"));
   data.tick(2);check(data.read("a:live").equals("1")); ScreenBindings.publish(key,new JsonArray()); data.tick(3);
   check(data.read("empty:a:live").equals("true"));
     ActionQueue.Step step=ActionQueue.parse("open_screen(a:hello)").getFirst();
   check(step.action().equals("open_screen")&&step.value().equals("a:hello"));
     List<ActionQueue.Step> seq=ActionQueue.parse("[{\"action\":\"set\",\"value\":\"x,enabled\",\"delay_ms\":5,\"on_error\":\"continue\",\"if\":{\"and\":[\"true\"]}},{\"action\":\"update\"}]");
   check(seq.size()==2); check(seq.getFirst().delayMs()==5 && seq.getFirst().continueOnError());
   check(r.allowed(seq.getFirst().condition()));
   for(String text: List.of("bad", "!", "[]", "a".repeat(8193), "bad;name(value)",
          "{\"action\":\"copy\",\"delay_ms\":60001}",
          "{\"action\":\"copy\",\"delay_ms\":4294967296}",
          "{\"action\":\"set\",\"if\":"+"[".repeat(80)+"true"+"]".repeat(80)+"}",
          "["+"{\"action\":\"update\"},".repeat(32)+"{\"action\":\"update\"}]")) {
     boolean rejected=false; try { ActionQueue.parse(text); }catch(RuntimeException e){ rejected=true; }
     check(rejected);
   }
   check(PageRuntime.checkedLink("https://example.org").getHost().equals("example.org"));
   for(String url: List.of("http://example.org", "javascript:alert(1)", "file:///a", "https://user@example.org", "https:example.org","//example.org")) {
      boolean rejected=false; try {PageRuntime.checkedLink(url);}catch(IllegalArgumentException e){rejected=true;} check(rejected);
   }
   long old=ScreenBindings.revision(key);
     Identifier another=Identifier.parse("b:second"); ScreenBindings.register(another,ScreenBindings.Refresh.EVENT,s->new JsonPrimitive(1));
   check(ScreenBindings.revision(key)==old);
   ScreenBindings.invalidate(); check(ScreenBindings.revision(key)>old);
   for (int i=0;i<100;i++) check(r.allowed("var:page>=1"));
   System.out.println("PASS runtime assertions="+assertions);
 }
}
