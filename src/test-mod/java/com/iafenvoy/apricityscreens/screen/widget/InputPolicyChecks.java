package com.iafenvoy.apricityscreens.screen.widget;

/** Headless checks for navigation order and reversible native overrides. */
public final class InputPolicyChecks {
    private static int count;

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("input policy " + (count + 1));
        count++;
    }

    public static void main(String[] args) {
        check(InputPolicy.order(null, false) < 0);
        check(InputPolicy.order(null, true) == Integer.MAX_VALUE);
        check(InputPolicy.order(" -3 ", true) < 0);
        check(InputPolicy.order("-1", true) < 0);
        check(InputPolicy.order("2", false) < InputPolicy.order("0", true));
        check(InputPolicy.order("2", false) > InputPolicy.order("1", false));
        check(InputPolicy.order("0", false) == Integer.MAX_VALUE);
        check(InputPolicy.order("1.5", false) < 0);
        check(InputPolicy.order("2147483647", true) < Integer.MAX_VALUE);
        check(InputPolicy.nextIndex(-1, 0, true) == -1);
        check(InputPolicy.nextIndex(-1, 4, false) == 0);
        check(InputPolicy.nextIndex(-1, 4, true) == 3);
        check(InputPolicy.nextIndex(0, 4, true) == 3);
        check(InputPolicy.nextIndex(3, 4, false) == 0);
        check(InputPolicy.nextIndex(3, 4, true) == 2);
        check(InputPolicy.nextIndex(0, 1, true) == 0);
        check(!InputPolicy.crossed(null, 1, 1));
        check(!InputPolicy.crossed(.6, .7, .8));
        check(InputPolicy.crossed(.7, .8, .8));
        check(!InputPolicy.crossed(.8, .9, .8));
        check(!InputPolicy.crossed(.9, .4, .8));
        check(InputPolicy.crossed(.4, 1, .8));
        check(InputPolicy.revealDelta(20, 50, 10, 70) == 0);
        check(InputPolicy.revealDelta(5, 30, 10, 70) == -5);
        check(InputPolicy.revealDelta(50, 80, 10, 70) == 10);
        check(InputPolicy.revealDelta(80, 200, 10, 70) == 70);
        InputPolicy.Flag flag = new InputPolicy.Flag(true);
        check(!flag.apply(true, false));
        check(!flag.apply(false, false));
        check(flag.apply(false, true));
        check(!flag.apply(false, true));
        check(!flag.apply(false, false));
        check(!flag.apply(false, true));
        check(flag.apply(true, true));
        InputPolicy.Flag disabled = new InputPolicy.Flag(false);
        check(!disabled.apply(false, true));
        check(!disabled.apply(true, false));
        check(disabled.apply(false, true));
        System.out.println("Input policy checks passed: " + count);
    }
}
