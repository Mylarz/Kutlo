package studio.pulse;

// Normalized response of a damped spring released from rest.
final class Motion {
  private Motion() {}

  static float settle(float t, double damping, double frequency) {
    if (t <= 0) return 0;
    if (t >= 1) return 1;
    double phase = t * frequency;
    return (float)
        (1 - Math.exp(-damping * t) * (Math.cos(phase) + damping / frequency * Math.sin(phase)));
  }

  static float release(float t) {
    return settle(t, 6.1, 10.4);
  }

  static float sheet(float t) {
    return settle(t, 7.6, 7.7);
  }

  static boolean dismiss(float distance, int span, float velocity) {
    return distance > 0
        && velocity > -650
        && (distance > span * .28f || velocity > 850 && distance > span * .045f);
  }
}
