package org.microcore.genesis.lab;

/** Latest-query gate: the UI thread advances the epoch; IO workers only read it. */
final class RegistryQueryEpoch {
    private volatile int epoch;
    int advance(){return ++epoch;}
    boolean isCurrent(int ticket){return ticket==epoch;}
}
