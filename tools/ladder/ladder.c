// ladder.c: a Moog-style 24 dB/octave transistor ladder low-pass (four one-pole stages, tanh in each, resonance
// fed back from the last stage, 2x oversampled), for tools/make_mellotron_basses.py. Built by that script with cc.
#include <math.h>
void ladder(const double *in, double *out, int n, const double *cutoff, double res, double drive, double sr) {
    double s[4] = {0, 0, 0, 0}, last = 0;
    for (int i = 0; i < n; i++) {
        double fc = cutoff[i]; if (fc > sr * 0.45) fc = sr * 0.45; if (fc < 10) fc = 10;
        double g = 1.0 - exp(-2.0 * M_PI * fc / (2.0 * sr));          // one-pole coefficient at the 2x rate
        double x = in[i] * drive;
        for (int os = 0; os < 2; os++) {
            double u = tanh(x - 4.0 * res * last);                     // resonance: the output fed back
            s[0] += g * (u - tanh(s[0]));
            s[1] += g * (tanh(s[0]) - tanh(s[1]));
            s[2] += g * (tanh(s[1]) - tanh(s[2]));
            s[3] += g * (tanh(s[2]) - tanh(s[3]));
            last = s[3];
        }
        out[i] = last * (1.0 + res);                                    // make up some of the level resonance takes
    }
}
