// PLI.md describes numeric formats, rounding and the guest storage model.
package esa390.pli;

import static java.math.RoundingMode.*;

import java.math.*;
import java.util.*;

/** Typed numeric conversions shared by declarations, field stores and arithmetic. */
final class Arithmetic {
  /** Only static helpers are needed. */
  private Arithmetic() {}

  /** Precision for nonterminating intermediate results. */
  static final MathContext WORK = new MathContext(80, HALF_EVEN);

  /**
   * Immutable numeric declaration.
   *
   * @param floating floating instead of fixed
   * @param binary radix two instead of ten
   * @param digits declared precision
   * @param scale fixed point fraction count
   * @param varying minimize packed length
   * @param unsigned reject negative values
   * @param hex radix sixteen mainframe floating point
   */
  record Format(
      boolean floating,
      boolean binary,
      int digits,
      int scale,
      boolean varying,
      boolean unsigned,
      boolean hex) {
    /**
     * Create a decimal or binary descriptor.
     *
     * @param f floating point
     * @param b binary radix
     * @param p precision
     * @param s scale
     * @param v varying storage
     * @param u unsigned
     */
    Format(boolean f, boolean b, int p, int s, boolean v, boolean u) {
      this(f, b, p, s, v, u, false);
    }

    /**
     * Check the supported declaration ranges.
     *
     * @param floating floating point
     * @param binary binary radix
     * @param digits declared precision
     * @param scale fixed scale
     * @param varying variable packed size
     * @param unsigned unsigned field
     * @param hex hexadecimal floating point
     */
    Format {
      int max = hex ? 28 : floating ? (binary ? 113 : 34) : (binary ? (unsigned ? 64 : 63) : 31);
      if (digits < 1
          || digits > max
          || Math.abs((long) scale) > max
          || floating && scale != 0
          || varying && (binary || floating))
        throw new IllegalArgumentException("PL/I invalid precision, scale or VARYING attribute");
    }

    /**
     * Select the next hardware precision tier.
     *
     * @return precision of the selected floating format
     */
    int width() {
      if (hex) return digits <= 6 ? 6 : digits <= 14 ? 14 : 28;
      return binary
          ? (digits <= 24 ? 24 : digits <= 53 ? 53 : 113)
          : (digits <= 7 ? 7 : digits <= 16 ? 16 : 34);
    }

    /**
     * Count the logical payload without descriptor overhead.
     *
     * @return maximum numeric payload size in bytes
     */
    int bytes() {
      return floating
          ? (width() <= (binary ? 24 : 7) ? 4 : width() <= (binary ? 53 : 16) ? 8 : 16)
          : binary ? (digits + (unsigned ? 0 : 1) + 7) / 8 : digits / 2 + 1;
    }

    /**
     * Convert a value on assignment. Fixed fractions truncate toward zero.
     *
     * @param value input scalar
     * @return checked value carrying its floating format or its packed bytes
     */
    Scalar store(Object value) {
      BigDecimal x = decimal(value);
      if (unsigned && x.signum() < 0) throw new ArithmeticException("PL/I negative UNSIGNED");
      if (floating) return new Scalar(roundFloat(x), this, null);
      if (binary) {
        BigDecimal unit = two(-scale);
        BigInteger n = x.divide(unit, 0, DOWN).toBigIntegerExact();
        if (n.bitLength() > digits) throw new ArithmeticException("PL/I FIXED BIN overflow");
        return new Scalar(new BigDecimal(n).multiply(unit), this, null);
      }
      BigDecimal y = x.setScale(scale, DOWN);
      if (y.precision() > digits) throw new ArithmeticException("PL/I FIXED DEC overflow");
      return new Scalar(y, this, pack(y, varying ? y.precision() : digits, unsigned));
    }

    /**
     * Quantize to the nearest representable value, including subnormal steps.
     *
     * @param x unrounded value
     * @return finite rounded number
     */
    BigDecimal roundFloat(BigDecimal x) {
      if (x.signum() == 0) return BigDecimal.ZERO;
      int p = width();
      int max =
          binary ? (p == 24 ? 127 : p == 53 ? 1023 : 16383) : (p == 7 ? 96 : p == 16 ? 384 : 6144);
      int exponent = x.precision() - x.scale() - 1;
      if (hex) {
        if (Math.abs(exponent) > 100)
          throw new ArithmeticException("PL/I hexadecimal exponent range");
        int e = 0;
        BigDecimal norm = x.abs(), radix = BigDecimal.valueOf(16);
        while (norm.compareTo(BigDecimal.ONE) >= 0) {
          norm = norm.divide(radix);
          e++;
        }
        while (norm.multiply(radix).compareTo(BigDecimal.ONE) < 0) {
          norm = norm.multiply(radix);
          e--;
        }
        if (e < -64 || e > 63) throw new ArithmeticException("PL/I FLOAT HEX exponent range");
        BigDecimal step = two(4 * (e - p));
        BigDecimal y = x.divide(step, 0, HALF_EVEN).multiply(step);
        if (y.abs().compareTo(two(252)) >= 0)
          throw new ArithmeticException("PL/I FLOAT HEX overflow");
        return y.stripTrailingZeros();
      }
      if (binary) {
        if (Math.abs(exponent) > 5000) throw new ArithmeticException("PL/I binary exponent range");
        int e = (int) Math.floor(exponent * 3.321928094887362);
        BigDecimal power = two(e);
        while (x.abs().compareTo(power) < 0) {
          e--;
          power = power.divide(BigDecimal.TWO);
        }
        while (x.abs().compareTo(power.multiply(BigDecimal.TWO)) >= 0) {
          e++;
          power = power.multiply(BigDecimal.TWO);
        }
        BigDecimal step = two(Math.max(e, 1 - max) - p + 1);
        BigDecimal rounded = x.divide(step, 0, HALF_EVEN).multiply(step);
        if (rounded.abs().compareTo(two(max + 1)) >= 0)
          throw new ArithmeticException("PL/I FLOAT BIN overflow");
        if (rounded.signum() == 0) throw new ArithmeticException("PL/I FLOAT BIN underflow");
        return rounded.stripTrailingZeros();
      }
      BigDecimal y =
          x.setScale(p - 1 - Math.max(exponent, 1 - max), HALF_EVEN).stripTrailingZeros();
      if (y.precision() - y.scale() - 1 > max)
        throw new ArithmeticException("PL/I FLOAT DEC overflow");
      if (y.signum() == 0) throw new ArithmeticException("PL/I FLOAT DEC underflow");
      return y;
    }
  }

  /** Numeric value with its storage descriptor. */
  static final class Scalar extends Number {
    /** Canonical precise value. */
    final BigDecimal value;

    /** Type of the receiving declaration. */
    final Format type;

    /** Packed bytes for fixed decimal. */
    final byte[] packed;

    /**
     * Create an already checked value.
     *
     * @param v mathematical value
     * @param t descriptor
     * @param b packed representation or null
     */
    Scalar(BigDecimal v, Format t, byte[] b) {
      value = v;
      type = t;
      packed = b;
    }

    @Override
    public int intValue() {
      return value.intValue();
    }

    @Override
    public long longValue() {
      return value.longValue();
    }

    @Override
    public double doubleValue() {
      return value.doubleValue();
    }

    @Override
    public float floatValue() {
      return value.floatValue();
    }

    @Override
    public String toString() {
      return value.stripTrailingZeros().toPlainString();
    }
  }

  /**
   * Compute powers without a binary64 conversion.
   *
   * @param n signed binary exponent
   * @return exact power of two
   */
  static BigDecimal two(int n) {
    return n >= 0
        ? new BigDecimal(BigInteger.ONE.shiftLeft(n))
        : new BigDecimal(BigInteger.valueOf(5).pow(-n), -n);
  }

  /**
   * Convert input to a bounded decimal.
   *
   * @param x value or decimal literal
   * @return bounded decimal representation
   */
  static BigDecimal decimal(Object x) {
    if (x instanceof Scalar v) return v.value;
    if (x instanceof Picture.Edited e) return e.value();
    if (x instanceof BigDecimal d) return d;
    BigDecimal d = new BigDecimal(x.toString().strip());
    if (Math.abs((long) d.scale()) > 20000 || d.precision() > 20000)
      throw new ArithmeticException("PL/I number too large");
    return d;
  }

  /**
   * Pack the digits with a trailing sign nibble.
   *
   * @param x value at declared scale
   * @param p digit count
   * @param unsigned use F sign
   * @return sign-terminated packed BCD
   */
  static byte[] pack(BigDecimal x, int p, boolean unsigned) {
    String digits = x.unscaledValue().abs().toString();
    int size = p / 2 + 1;
    return HexFormat.of()
        .parseHex(
            "0".repeat(2 * size - 1 - digits.length())
                + digits
                + (unsigned ? "F" : x.signum() < 0 ? "D" : "C"));
  }

  /**
   * Decode and validate the sign and digit nibbles.
   *
   * @param hex packed bytes as hex
   * @param scale decimal scale
   * @return decoded packed value
   */
  static BigDecimal unpack(String hex, int scale) {
    if (!hex.matches("(?i)(?:[0-9]{2}){0,15}[0-9][A-F]") || Math.abs((long) scale) > 31)
      throw new ArithmeticException("PL/I invalid packed decimal");
    String h = hex.toUpperCase(Locale.ROOT);
    return new BigDecimal(
        new BigInteger(
            (h.endsWith("D") || h.endsWith("B") ? "-" : "") + h.substring(0, h.length() - 1)),
        scale);
  }

  /**
   * Select the floating format for an expression.
   *
   * @param a left operand
   * @param b right operand
   * @return promoted floating precision, or null for fixed arithmetic
   */
  static Format promote(Object a, Object b) {
    Format x = a instanceof Scalar s && s.type.floating ? s.type : null;
    Format y = b instanceof Scalar s && s.type.floating ? s.type : null;
    if (x == null) return y;
    if (y == null) return x;
    if (x.hex != y.hex) return x.hex ? y : x;
    if (x.binary != y.binary) return x.binary ? y : x;
    return x.width() >= y.width() ? x : y;
  }

  /**
   * Compute first and round once at the result boundary.
   *
   * @param op arithmetic operator
   * @param a left operand
   * @param b right operand
   * @return result rounded at the expression boundary
   */
  static Object calc(String op, Object a, Object b) {
    Format fmt = promote(a, b);
    BigDecimal x = decimal(a), y = decimal(b);
    BigDecimal z =
        switch (op) {
          case "+" -> x.add(y);
          case "-" -> x.subtract(y);
          case "*" -> x.multiply(y);
          case "/" -> x.divide(y, WORK);
          case "MOD" -> x.subtract(x.divide(y, 0, FLOOR).multiply(y));
          case "**" -> {
            if (y.stripTrailingZeros().scale() > 0)
              yield x.signum() == 0 && y.signum() > 0
                  ? BigDecimal.ZERO
                  : RealMath.exp(RealMath.log(x).multiply(y, WORK));
            int n = y.intValueExact();
            if (Math.abs((long) n) > 65536) throw new ArithmeticException("PL/I exponent limit");
            yield x.pow(n, WORK);
          }
          default -> throw new IllegalArgumentException(op);
        };
    if (Math.abs((long) z.scale()) > 40000 || z.precision() > 40000)
      throw new ArithmeticException("PL/I intermediate size limit");
    return fmt == null ? z : fmt.store(z);
  }
}
