/* bowed.c: a bowed string, physically modelled (a digital waveguide after McIntyre, Schumacher & Woodhouse, 1983,
 * and Smith's bowed-string waveguide): the string is two delay lines, nut side and bridge side, the bow sits between
 * them and grips or slips by a friction curve, the bridge end loses a little top on every trip. Everything else
 * (the body, the room) is done after, in Python. One note: out[n].
 *   f0       the pitch (Hz)        beta   the bow's place along the string (0.08 near the bridge .. 0.2)
 *   force    the bow's pressure (the friction curve's slope, 1.5 .. 5)
 *   vel[n]   the bow's speed, sample by sample (the bow stroke: rise, hold, lift)
 *   pitch[n] the pitch, as a ratio, sample by sample (vibrato, a slide in)
 *   loss     the bridge reflection's lowpass (0.2 dark .. 0.7 bright)         seed   the bow hair's noise */
#include <math.h>
#include <stdlib.h>
#include <string.h>

#define MAXD 8192
typedef struct { double buf[MAXD]; int w; } Line;

static double readf(Line *l, double d) {           /* the line's output d samples back (linear) */
    double p = l->w - d;
    while (p < 0) p += MAXD;
    int i = (int)p; double f = p - i;
    return l->buf[i % MAXD] * (1 - f) + l->buf[(i + 1) % MAXD] * f;
}
static void put(Line *l, double x) { l->buf[l->w] = x; l->w = (l->w + 1) % MAXD; }

static double bowtable(double v, double force) {   /* how hard the hair grips at a slip speed v (STK's bow table) */
    double s = fabs(v * force + 0.001) + 0.75;
    s = pow(s, -4.0);
    return s > 1.0 ? 1.0 : (s < 0.01 ? 0.01 : s);
}

void bowed(double *out, int n, double rate, double f0, double beta, double force, const double *vel,
           const double *pitch, double loss, unsigned seed) {
    static Line neck, bridge;
    memset(&neck, 0, sizeof neck); memset(&bridge, 0, sizeof bridge);
    double lp = 0, dcx = 0, dcy = 0;
    srand(seed);
    for (int i = 0; i < n; i++) {
        double len = rate / (f0 * pitch[i]) - loss / (1.0 - loss); /* the loop, minus the bridge filter's delay */
        if (len < 8) len = 8; if (len > MAXD - 4) len = MAXD - 4;
        double nb = len * beta, nn = len - nb;
        double fromBridge = readf(&bridge, nb), fromNeck = readf(&neck, nn);
        lp += (1.0 - loss) * (fromBridge - lp);             /* the bridge: a one-pole lowpass, and a small loss */
        double bridgeRefl = -0.995 * lp;
        double nutRefl = -fromNeck;
        double stringVel = bridgeRefl + nutRefl;
        double hair = ((rand() / (double)RAND_MAX) - 0.5) * 0.004 * vel[i];
        double dv = vel[i] + hair - stringVel;
        double nv = dv * bowtable(dv, force);
        put(&neck, bridgeRefl + nv);
        put(&bridge, nutRefl + nv);
        double y = fromBridge;
        dcy = y - dcx + 0.9995 * dcy; dcx = y;              /* no DC */
        out[i] = dcy;
    }
}
