package dev.movingcastle.interstice.ports.concilium.entity;

/**
 * The four states of a fae caravan's captors (C4b, design note {@code docs/design/c4b-captor-states.md}), kept on the
 * {@link FaeCage} and flipped by events, never by polling: MARCH (the ravager tows), GUARD (parked), ALARM (the cage was struck
 * or the fae smashed out), ROUT (both Bulwarks down, the ravager drags the cart away).
 */
public enum CaptorState {
    MARCH,
    GUARD,
    ALARM,
    ROUT
}
