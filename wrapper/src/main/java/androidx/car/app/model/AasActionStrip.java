package androidx.car.app.model;

/**
 * Experimental for Car App 1.7.0. NavigationTemplate requires a strip, but
 * Builder.build() rejects zero actions. Keep the internal dependency here.
 */
public final class AasActionStrip {
    private AasActionStrip() {}
    public static ActionStrip empty() {
        return new ActionStrip(new ActionStrip.Builder());
    }
}
