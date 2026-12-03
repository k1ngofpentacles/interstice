package dev.movingcastle.interstice.ports.concilium.fae;

/** What a Tally Knot use shows (C4c): answered, thin land, cult near, nothing to give. Sent as a byte id. */
public enum KnotCue {
    ANSWER, THIN, CULT, EMPTY;

    public byte id() {
        return (byte) ordinal();
    }

    public static KnotCue byId(byte id) {
        KnotCue[] all = values();
        return id >= 0 && id < all.length ? all[id] : EMPTY;
    }
}
