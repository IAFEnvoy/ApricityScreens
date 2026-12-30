package com.iafenvoy.apricityscreens.client;

import com.google.gson.JsonArray;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.runtime.value.PageValues;
import com.iafenvoy.apricityscreens.runtime.value.Requirements;
import net.minecraft.resources.Identifier;

import java.util.HashMap;

public final class ValueChecks {
    private static int count;

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Value check " + (count + 1));
        count++;
    }

    static void main(String[] args) {
        run();
    }

    public static void run() {
        PageValues page = new PageValues(null, null, Identifier.parse("demo:values"), new HashMap<>(), new HashMap<>());
        Requirements req = new Requirements(page::read, () -> page.context(false));
        check(page.change("set", "x,7.50"));
        check(req.allowed("{\"type\":\"number\",\"bind\":\"var:x\",\"value\":7.5}"));
        check(!req.allowed("{\"type\":\"number\",\"bind\":\"var:x\",\"op\":\"!=\",\"value\":\"NaN\"}"));
        check(page.change("subtract", "x,1.5"));
        check(page.change("divide", "x,2"));
        check(!page.change("divide", "x,0"));
        check(page.read("var:x").equals("3"));
        check(page.change("compute", "y,{\"op\":\"add\",\"args\":[1,{\"bind\":\"var:x\"}]}"));
        check(req.allowed("{\"type\":\"number\",\"bind\":\"var:x\",\"op\":\"<\",\"value_bind\":\"var:y\"}"));
        check(page.change("toggle", "session:flag"));
        check(req.allowed("{\"type\":\"boolean\",\"bind\":\"session:flag\",\"value\":true}"));
        check(!req.allowed("{\"type\":\"boolean\",\"bind\":\"var:x\",\"value\":false}"));
        check(page.detached().change("unset", "session:flag"));
        check(page.read("session:flag").isEmpty());
        check(page.change("list_set", "items,[\"Alice\",\"Bob\"]"));
        check(page.change("list_insert", "list:items,2,\"Test\""));
        check(page.change("list_replace", "items,0,\"Beth\""));
        check(page.change("list_remove", "items,2"));
        check(!page.change("list_replace", "items,2,\"oops\""));
        check(!page.change("list_insert", "items,-1,0"));
        check(!page.change("list_set", "items,[bad]"));
        check(!page.change("list_set", "items,[" + "0,".repeat(256) + "1]"));
        check(!page.change("list_set", "items," + "[".repeat(40) + "]".repeat(40)));
        check(!page.change("list_set", "items,[\"" + "a".repeat(8192) + "\"]"));
        check(!req.allowed("empty:list:items"));
        check(req.allowed("{\"bind\":\"list:items\",\"type\":\"list\",\"op\":\"contains\",\"value\":\"Bob\"}"));
        check(!req.allowed("{\"bind\":\"list:items\",\"type\":\"list\",\"op\":\"contains\",\"value\":\"Bo\"}"));
        check(req.allowed("{\"bind\":{\"op\":\"size\",\"args\":[{\"bind\":\"list:items\"}]},\"value\":2}"));
        check(page.read("{\"op\":\"join\",\"args\":[{\"bind\":\"list:items\"},\", \"]}").equals("Beth, Bob"));
        check(page.read("{\"op\":\"index_of\",\"args\":[{\"bind\":\"list:items\"},\"Bob\"]}").equals("1"));
        check(page.read("{\"op\":\"index_of\",\"args\":[{\"bind\":\"list:items\"},\"BOB\",true]}").equals("1"));
        check(!req.allowed("{\"bind\":\"var:x\",\"type\":\"list\",\"op\":\"contains\",\"value\":\"3\"}"));
        check(page.change("list_clear", "items"));
        check(req.allowed("empty:list:items"));
        check(page.change("list_set", "items,[{\"name\":\"Ada\"}]"));
        check(page.read("{\"op\":\"field\",\"args\":[{\"op\":\"get\",\"args\":[{\"bind\":\"list:items\"},0]},\"name\"]}").equals("Ada"));
        check(page.read("{\"op\":\"substring\",\"args\":[\"a🪐b\",1,2]}").equals("🪐"));
        check(page.read("{\"op\":\"upper\",\"args\":[{\"op\":\"trim\",\"args\":[\" hello \"]}]}").equals("HELLO"));
        check(page.read("{\"op\":\"concat\",\"args\":[\"HP \",{\"op\":\"decimal\",\"args\":[1.235,2]}]}").equals("HP 1.24"));
        check(page.read("{\"op\":\"default\",\"args\":[{\"bind\":\"var:missing\"},\"ok\"]}").equals("ok"));
        check(page.read("{\"op\":\"divide\",\"args\":[1,0]}").isEmpty());
        check(!page.change("compute", "x,{\"bind\":\"{}\"}"));
        check(!page.change("compute", "x,{\"op\":\"mod\",\"args\":[1,0]}"));
        check(!page.change("compute", "x,{\"op\":\"decimal\",\"args\":[1,100000]}"));
        check(page.read("var:x").equals("3"));
        Identifier key = Identifier.parse("demo:values");
        int[] calls = {0};
        ScreenBindings.register(key, ScreenBindings.Refresh.EVENT, screen -> {
            JsonArray values = new JsonArray();
            values.add(++calls[0]);
            return values;
        });
        String first = "{\"op\":\"get\",\"args\":[{\"bind\":\"demo:values\"},0]}";
        page.tick(1);
        check(page.read(first).equals("1"));
        page.tick(2);
        check(page.read(first).equals("1"));
        ScreenBindings.invalidate(key);
        page.tick(3);
        check(page.read(first).equals("2"));
        System.out.println("PASS values assertions=" + count);
    }
}
