package dev.movingcastle.interstice.ports.concilium.client.mob;

/**
 * How the gibbet cart rides (lq-247): the numbers and the pure sums, with no client class in them, so a test or a tool can read them.
 * {@code FaeCageRenderer} keeps the state per cart and calls these only when a cart is drawn.
 *
 * <p>What a real two-wheeled cart does. Its wheels roll: a wheel of radius r turns by (distance / r) radians, and in a turn the outer
 * wheel rolls further than the inner one by (turn x half the track). Its pole is carried by the animal, so the pole's tip is at the
 * animal's height and the axle is on the ground under the wheels: when the animal steps up, the nose rises and the bed tips back;
 * when the wheels reach the step they ride up it, and the bed comes level again. The weight sits on the axle, so the cart tips about it.
 * The game moves the cart up a whole block in one tick, so the drawn height is eased after it.
 */
public final class CartRide {
    /** The wheel's radius and half the distance between the wheels, in blocks (the generator's 9.2 and 16.5 pixels). */
    public static final float WHEEL_RADIUS = 9.2F / 16.0F;
    public static final float HALF_TRACK = 16.5F / 16.0F;
    /** The axle above the ground and the chain's top above the axle, in blocks (11 and 40 pixels). */
    public static final float AXLE_HEIGHT = 11.0F / 16.0F;
    public static final float HANG_ABOVE_AXLE = 40.0F / 16.0F;
    /** From the axle to the ravager, in blocks ({@code FaeCage.TOW_GAP}). */
    public static final float POLE = 2.5F;
    /** A ravager further off than this is not pulling: the pole counts as level. */
    public static final float HITCH_RANGE = 4.5F;

    /** The pole's hinge on the bed's front: ahead of the axle and above it (20 and 3 pixels), and the pole's length to the ring (18). */
    public static final float HINGE_AHEAD = 20.0F / 16.0F;
    public static final float HINGE_ABOVE_AXLE = 3.0F / 16.0F;
    public static final float POLE_LENGTH = 18.0F / 16.0F;
    /** The ring under the ravager's girth hangs this far behind the ravager's middle (2 pixels). */
    public static final float RING_BEHIND = 2.0F / 16.0F;
    /** The most the pole is turned at its hinge (radians) and the range it is stretched over to stay in the ring. */
    public static final float POLE_MAX_TURN = 0.9F;
    public static final float POLE_MIN_STRETCH = 0.75F;
    public static final float POLE_MAX_STRETCH = 1.5F;
    /** Going up a step, the drawn cart is on top after this many blocks forward. */
    public static final float CLIMB_RUN = 0.4F;
    /**
     * How far ahead of its front a moving cart looks for a step (blocks): {@link #CLIMB_RUN} plus the bit the wheels' rims stand out
     * past the cart's box, so the wheels are on top as their rims reach the step's face. The box is where the cart will be at the
     * end of the tick and the cart is drawn up to a tick behind it, so the look is early by that much, never late. At 0.65 the cart
     * hung a block up in the air a third of a block short of the step.
     */
    public static final float STEP_REACH = 0.48F;

    /** The drawn height closes this share of its gap per tick, never faster than {@link #STEP_MAX_SPEED} blocks a tick. */
    public static final float STEP_EASE = 0.35F;
    public static final float STEP_MAX_SPEED = 0.2F;
    /** A gap larger than this is a teleport or a long fall: no easing. */
    public static final float SNAP_GAP = 2.5F;
    /**
     * The share of the true tilt that is drawn, and its limit as a sine (about 15 degrees). A whole block under the nose would be 24
     * degrees: true for a cart, but with a mast three blocks tall it throws the cage a block and a half back.
     */
    public static final float PITCH_SHARE = 0.62F;
    public static final float PITCH_MAX_SIN = 0.26F;
    /** The most a cart is taken to have turned between two draws, in degrees. */
    public static final float TURN_MAX_DEG = 30.0F;

    private CartRide() {
    }

    /** The drawn height after {@code dt} ticks, on its way from {@code from} to {@code to}. */
    public static double ease(double from, double to, float dt) {
        double gap = to - from;
        if (Math.abs(gap) > SNAP_GAP) {
            return to;
        }
        double step = gap * (1.0 - Math.pow(1.0 - STEP_EASE, dt));
        double most = STEP_MAX_SPEED * dt;
        return from + Math.max(-most, Math.min(most, step));
    }

    /**
     * As {@link #ease}, for the height under the wheels. The game lifts the cart a whole block at the moment its front meets a step,
     * half a block before the axle reaches it. Eased by time alone, a cart at a ravager's pace was a block further on before it was up,
     * drawn inside the step (the user: "fix the cart dip"). So going up it also rises with the ground covered, {@code travelled}
     * blocks since the last draw, whichever is faster: it is on top within {@link #CLIMB_RUN} blocks. The renderer passes the top of the
     * step ahead as {@code to} before the game lifts the cart, so the climb is over when the wheels get there. Going down it only eases.
     */
    public static double ride(double from, double to, float dt, double travelled) {
        double eased = ease(from, to, dt);
        if (to <= from || to - from > SNAP_GAP) {
            return eased;
        }
        return Math.min(to, Math.max(eased, from + travelled / CLIMB_RUN));
    }

    /**
     * The pole, hinged on the bed's front and pinned through the ring under the ravager: {@code out[0]} is the radians it is turned up at
     * the hinge against the bed, {@code out[1]} the stretch along its length that keeps its pin in the ring. {@code ringRise} is how much
     * higher the ravager stands than the drawn wheels (blocks), {@code ringAhead} how far ahead of the axle the ring is, {@code bedPitch}
     * the bed's drawn tilt. Level ground at tow distance gives 0 and 1.
     */
    public static void pole(double ringRise, double ringAhead, float bedPitch, float[] out) {
        double cos = Math.cos(bedPitch);
        double sin = Math.sin(bedPitch);
        double hingeAhead = HINGE_AHEAD * cos - HINGE_ABOVE_AXLE * sin;
        double hingeUp = HINGE_ABOVE_AXLE * cos + HINGE_AHEAD * sin;
        double up = HINGE_ABOVE_AXLE + ringRise - hingeUp;
        double ahead = Math.max(0.2, ringAhead - hingeAhead);
        double turn = Math.atan2(up, ahead) - bedPitch;
        out[0] = (float) Math.max(-POLE_MAX_TURN, Math.min(POLE_MAX_TURN, turn));
        out[1] = (float) Math.max(POLE_MIN_STRETCH, Math.min(POLE_MAX_STRETCH, Math.sqrt(up * up + ahead * ahead) / POLE_LENGTH));
    }

    /** The bed's tilt in radians, nose up positive, from the heights of the pole's tip and of the ground under the wheels. */
    public static float pitch(double poleTipY, double wheelGroundY) {
        double sin = PITCH_SHARE * (poleTipY - wheelGroundY) / POLE;
        return (float) Math.asin(Math.max(-PITCH_MAX_SIN, Math.min(PITCH_MAX_SIN, sin)));
    }

    /**
     * Radians one wheel rolls forward when the cart's middle goes {@code forward} blocks along its pole and the cart turns
     * {@code turnDeg} degrees to its right (the game's yaw grows that way): the left wheel is then the outer one.
     */
    public static float roll(float forward, float turnDeg, boolean leftWheel) {
        float turn = Math.max(-TURN_MAX_DEG, Math.min(TURN_MAX_DEG, turnDeg)) * (float) (Math.PI / 180.0);
        return (forward + (leftWheel ? turn : -turn) * HALF_TRACK) / WHEEL_RADIUS;
    }
}
