package dev.aasm.fixture;
public final class Probe extends android.app.Application {
    boolean ready;
    public void onCreate(){super.onCreate(); ready=true;}
}
