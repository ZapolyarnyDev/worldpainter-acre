package io.github.zapolyarnydev.acre.bridge.api;

@FunctionalInterface
public interface HeightFunction {
    double apply(int x, int z, double height);
}
