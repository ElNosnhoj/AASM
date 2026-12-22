package com.mag.anyauto;

public class CarBoundsTest {
    public static void main(String[] args) {
        CarBounds area = new CarBounds();
        area.visibleReported();
        assert area.restoreFull(800,400,486,800,400);
        assert area.restoreFull(800,400,486,776,376);
        assert !area.restoreFull(800,400,486,486,400);
        assert !area.restoreFull(800,400,486,800,185);
        area.stableReported();
        assert !area.restoreFull(800,400,486,800,400);
        area.visibleReported();
        assert area.restoreFull(800,400,0,800,400);
        assert !area.restoreFull(800,400,776,800,400);
        System.out.println("CarBounds checks passed");
    }
}
