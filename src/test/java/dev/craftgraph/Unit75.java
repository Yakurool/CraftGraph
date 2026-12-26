package dev.craftgraph;

import static dev.craftgraph.Planner.*;
import java.util.*;

public class Unit75 {
  static void check(boolean ok, String label) {
    if (!ok) throw new AssertionError(label);
    System.out.println("PASS " + label);
  }

  public static void main(String[] args) {
    var pins = new ArrayList<>(List.of("piston", "furnace"));
    check("chest".equals(Mirror75.target(true, "chest", pins)), "active unpinned tab");
    Collections.reverse(pins);
    check("chest".equals(Mirror75.target(true, "chest", pins)), "reorder keeps mini target");
    check("furnace".equals(Mirror75.target(false, "chest", pins)), "legacy pin order");
    check(Mirror75.target(true, null, pins) == null, "last tab closed");
    pins.clear();
    check("chest".equals(Mirror75.target(true, "chest", pins)), "clear pins keeps mini target");

    Plan p = new Plan();
    Recipe smelt = new Recipe("smelt", "", "", false,
        List.of(new Input("ore", 1, 0, false)),
        List.of(new Output("iron", 1, 1), new Output("slag", 1, 1)));
    p.steps.put("smelt", smelt);
    p.selected.put("iron", smelt);
    p.links.add(new Link("raw/ore", "smelt", "ore"));
    p.links.add(new Link("smelt", "piston", "iron"));
    p.links.add(new Link("smelt", "bucket", "iron"));
    p.links.add(new Link("smelt", "waste", "slag"));
    p.links.add(new Link("piston", "machine", "piston"));
    p.links.add(new Link("raw/dust", "piston", "dust"));
    var up = Layout72.edges(p.links, true);
    var down = Layout72.edges(p.links, false);
    Set<String> focus = new HashSet<>(), red = new HashSet<>(), green = new HashSet<>();
    Mirror75.trace(p, "iron", p.steps.keySet(), up, down, focus, red, green);
    check(focus.equals(Set.of("smelt")), "white producer");
    check(red.equals(Set.of("smelt", "raw/ore")), "red ingredients");
    check(green.equals(Set.of("bucket", "piston", "machine")), "green consumers");
    check(!red.contains("raw/dust") && !green.contains("raw/dust"), "unrelated input dimmed");
    Mirror75.trace(p, "slag", p.steps.keySet(), up, down, focus, red, green);
    check(focus.contains("smelt") && green.equals(Set.of("waste")), "co-product trace");
    Mirror75.trace(p, null, p.steps.keySet(), up, down, focus, red, green);
    check(red.isEmpty() && green.isEmpty() && focus.isEmpty(), "clear selection");
    p.need.put("iron", 4L);
    check(Mirror75.progressWidth(p, "iron", 20) == 0, "not started");
    p.taken.put("iron", 1L);
    check(Mirror75.progressWidth(p, "iron", 20) == 5, "partial progress");
    check(Mirror75.progressWidth(p, "iron", 2) == 1, "tiny partial bar");
    p.taken.put("iron", 4L);
    check(Progress.done(p, "iron") && Mirror75.progressWidth(p, "iron", 20) == 20, "complete");
    p.need.put("iron", Long.MAX_VALUE);
    p.taken.put("iron", Long.MAX_VALUE - 1);
    check(Mirror75.progressWidth(p, "iron", 100) == 99, "no rounding to complete");
    check(Mirror75.progressWidth(p, "absent", 100) == 0, "missing item");
  }
}
