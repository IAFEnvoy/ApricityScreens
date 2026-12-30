package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.api.CustomScreens;
import com.iafenvoy.apricityscreens.runtime.action.ActionQueue;
import com.iafenvoy.apricityscreens.runtime.action.DetachedClose;
import com.iafenvoy.apricityscreens.runtime.value.PageValues;
import com.sighs.apricityui.init.Element;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class NavigationChecks implements ActionQueue.Target {
    private final List<String> trace = new ArrayList<>();
    private final ActionQueue queue = new ActionQueue(this, ScreenRouter::defer);

    @Override public boolean allowed(String condition) { return true; }

    @Override public boolean perform(Element source, ActionQueue.Step step, boolean trusted) {
        this.trace.add(step.action());
        return !step.value().equals("missing") && !step.value().equals("cycle");
    }

    @Override public void error(Element source, String field, String detail) {
        this.trace.add(detail);
    }

    private void submit(String target, boolean recover) {
        List<ActionQueue.Step> steps = ActionQueue.parse("""
                [{"action":"open_screen","value":"%s","on_error":"%s"},{"action":"set","value":"x,changed"}]
                """.formatted(target, recover ? "continue" : "stop"));
        this.queue.run(null, steps, 0, true, false);
    }

    private void expect(String... events) {
        if (!this.trace.equals(List.of(events))) throw new AssertionError(this.trace);
        this.trace.clear();
    }

    static void run() throws Exception {
        NavigationChecks test = new NavigationChecks();
        test.submit("missing", false);
        test.expect();
        ScreenRouter.drain();
        test.expect("open_screen", "rejected");
        test.submit("cycle", true);
        ScreenRouter.drain();
        test.expect("open_screen", "rejected", "set");
        test.submit("accepted", true);
        ScreenRouter.drain();
        test.expect("open_screen");
        test.submit("accepted", false);
        test.queue.cancelPending();
        ScreenRouter.drain();
        test.expect();
        for (int i=0;i<32;i++) if (!ScreenRouter.defer(() -> {})) throw new AssertionError();
        test.submit("accepted", false);
        test.expect("queue full");
        ScreenRouter.drain();
        if (ResourceScreen.validParameters(Map.of("__mounted","true"))
                || ResourceScreen.validParameters(Map.of("__list.secret","[]"))) throw new AssertionError();
        Identifier id = Identifier.parse("checks:visit");
        try (AutoCloseable handle = CustomScreens.onVisit((page, phase) -> test.trace.add(phase.name()))) {
            PageVisit visit = PageVisit.of(null);
            PageValues values = new PageValues(null, null, id, visit.variables, new HashMap<>());
            visit.variables.put("count", "0");
            visit.mount(id);
            visit.suspend(DetachedClose.capture("add(count,1)", values));
            visit.mount(id);
            visit.suspend(DetachedClose.capture("add(count,1)", values));
            PageVisit.clear();
            PageVisit.clear();
            test.expect("ENTER","SUSPEND","RESUME","SUSPEND","EXIT");
            if (!values.read("var:count").equals("1")) throw new AssertionError();
        }
        System.out.println("PASS navigation queue, reserved parameters and detached exit");
    }
}
