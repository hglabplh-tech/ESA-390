// PLI.md documents the finite real arithmetic model.
package esa390.pli;

import static esa390.pli.Arithmetic.*;
import static java.math.BigDecimal.*;

import java.math.*;

/**
 * Guard-digit algorithms for the real built-ins. Range reduction keeps the series short even for
 * extended-precision inputs.
 */
final class RealMath {
  /** No instance state. */
  private RealMath() {}

  /** Extra working digits for angle reduction. */
  static final BigDecimal PI =
      new BigDecimal(
          "3.141592653589793238462643383279502884197169399375105820974944592307816406286208998628034825342117067982148086513282306647093844609550582231725359408128");

  /** Quarter turn. */
  static final BigDecimal HALF_PI = PI.divide(TWO);

  /** Full turn. */
  static final BigDecimal TURN = PI.multiply(TWO);

  /** Natural log of ten for decimal exponent reduction. */
  static final BigDecimal LN10 =
      new BigDecimal(
          "2.302585092994045684017991454684364207601101488628772976033327900967572609677352480235997205");

  /**
   * Reduce the argument, sum the exponential series, then square back.
   *
   * @param x natural exponent
   * @return natural exponential
   */
  static BigDecimal exp(BigDecimal x) {
    if (x.abs().compareTo(valueOf(15000)) > 0)
      throw new ArithmeticException("PL/I exponential range");
    int n = 0;
    boolean inverse = x.signum() < 0;
    x = x.abs();
    while (x.compareTo(new BigDecimal("0.125")) > 0) {
      x = x.divide(TWO, WORK);
      n++;
    }
    BigDecimal term = ONE, sum = ONE;
    for (int i = 1; i < 200; i++) {
      term = term.multiply(x, WORK).divide(valueOf(i), WORK);
      BigDecimal next = sum.add(term, WORK);
      if (sum.compareTo(next) == 0) break;
      sum = next;
    }
    while (n-- > 0) sum = sum.multiply(sum, WORK);
    return inverse ? ONE.divide(sum, WORK) : sum;
  }

  /**
   * Expand twice the inverse hyperbolic tangent after root reduction.
   *
   * @param x positive real
   * @return natural logarithm
   */
  static BigDecimal log(BigDecimal x) {
    if (x.signum() <= 0) throw new ArithmeticException("PL/I logarithm domain");
    int e = x.precision() - x.scale() - 1;
    if (e == -1) e = 0;
    BigDecimal y = x.scaleByPowerOfTen(-e);
    for (int i = 0; i < 5; i++) y = y.sqrt(WORK);
    BigDecimal z = y.subtract(ONE).divide(y.add(ONE), WORK);
    return odd(z, false).multiply(valueOf(64), WORK).add(LN10.multiply(valueOf(e)), WORK);
  }

  /**
   * Evaluate the odd power series for atan or atanh on a small interval.
   *
   * @param z reduced argument
   * @param alternating alternate signs for circular atan
   * @return series sum
   */
  static BigDecimal odd(BigDecimal z, boolean alternating) {
    BigDecimal step = z.multiply(z, WORK);
    if (alternating) step = step.negate();
    BigDecimal sum = z;
    for (int i = 3; i < 500; i += 2) {
      z = z.multiply(step, WORK);
      BigDecimal next = sum.add(z.divide(valueOf(i), WORK), WORK);
      if (next.compareTo(sum) == 0) break;
      sum = next;
    }
    return sum;
  }

  /**
   * Use half-angle reduction before evaluating the arctangent.
   *
   * @param x slope
   * @return angle in radians
   */
  static BigDecimal atan(BigDecimal x) {
    if (x.signum() < 0) return atan(x.negate()).negate();
    if (x.compareTo(ONE) > 0) return HALF_PI.subtract(atan(ONE.divide(x, WORK)), WORK);
    for (int i = 0; i < 4; i++)
      x = x.divide(ONE.add(ONE.add(x.multiply(x, WORK)).sqrt(WORK)), WORK);
    return odd(x, true).multiply(valueOf(16), WORK);
  }

  /**
   * Reduce one argument modulo a full turn before evaluating Taylor terms.
   *
   * @param x radians
   * @param cos use even powers
   * @return sine or cosine
   */
  static BigDecimal trig(BigDecimal x, boolean cos) {
    if (x.precision() - x.scale() > 64)
      throw new ArithmeticException("PL/I angle too large for range reduction");
    x = x.remainder(TURN);
    if (x.abs().compareTo(PI) > 0) x = x.subtract(x.signum() < 0 ? TURN.negate() : TURN);
    if (x.abs().compareTo(HALF_PI) == 0) return cos ? ZERO : valueOf(x.signum());
    if (x.abs().compareTo(PI) == 0) return cos ? ONE.negate() : ZERO;
    BigDecimal term = cos ? ONE : x, sum = term, step = x.multiply(x, WORK).negate();
    for (int i = cos ? 2 : 3; i < 300; i += 2) {
      term = term.multiply(step, WORK).divide(valueOf(i * (i - 1)), WORK);
      BigDecimal next = sum.add(term, WORK);
      if (next.compareTo(sum) == 0) break;
      sum = next;
    }
    return sum;
  }

  /**
   * Compute a real function using guard digits before conversion to its target.
   *
   * @param name normalized function
   * @param args evaluated arguments
   * @return finite result
   */
  static BigDecimal compute(String name, Object[] args) {
    BigDecimal x = decimal(args[0]);
    if (name.equals("SIND") || name.equals("COSD") || name.equals("TAND")) {
      x =
          x.remainder(valueOf(360))
              .multiply(PI)
              .divide(valueOf(180), new MathContext(160, RoundingMode.HALF_EVEN));
      name = name.substring(0, 3);
    }
    return switch (name) {
      case "SIGN" -> valueOf(x.signum());
      case "SIN" -> trig(x, false);
      case "COS" -> trig(x, true);
      case "TAN" -> trig(x, false).divide(trig(x, true), WORK);
      case "ATAN" -> atan(x);
      case "ATAN2" -> {
        BigDecimal y = decimal(args[1]);
        if (y.signum() == 0) {
          if (x.signum() == 0) throw new ArithmeticException("PL/I ATAN2 domain");
          yield x.signum() > 0 ? HALF_PI : HALF_PI.negate();
        }
        BigDecimal a = atan(x.divide(y, WORK));
        yield y.signum() > 0 ? a : a.add(x.signum() < 0 ? PI.negate() : PI, WORK);
      }
      case "ASIN", "ACOS" -> {
        BigDecimal d = ONE.subtract(x.multiply(x)).sqrt(WORK);
        BigDecimal a =
            d.signum() == 0
                ? (x.signum() > 0 ? HALF_PI : HALF_PI.negate())
                : atan(x.divide(d, WORK));
        yield name.equals("ASIN") ? a : HALF_PI.subtract(a, WORK);
      }
      case "LOG" -> log(x);
      case "LOG10" -> log(x).divide(LN10, WORK);
      case "LOG2" -> log(x).divide(log(TWO), WORK);
      case "EXP" -> exp(x);
      case "SINH", "COSH", "TANH" -> {
        if (x.abs().compareTo(ONE.scaleByPowerOfTen(-40)) < 0) yield name.equals("COSH") ? ONE : x;
        BigDecimal a = exp(x), b = ONE.divide(a, WORK);
        yield switch (name) {
          case "SINH" -> a.subtract(b).divide(TWO, WORK);
          case "COSH" -> a.add(b).divide(TWO, WORK);
          default -> a.subtract(b).divide(a.add(b), WORK);
        };
      }
      default -> throw new IllegalArgumentException("PL/I unknown function " + name);
    };
  }
}
