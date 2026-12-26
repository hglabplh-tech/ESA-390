// PLI.md lists picture syntax and examples.
package esa390.pli;

import java.math.*;
import java.util.*;
import java.util.regex.*;

/** Compile a PL/I picture into a reusable field editor. */
final class Picture {
  /**
   * Edited output keeps the arithmetic value separate from display characters.
   *
   * @param value scaled numeric value
   * @param text display image
   */
  record Edited(BigDecimal value, String text) {
    @Override
    public String toString() {
      return text;
    }
  }

  /** Expanded mask. */
  final String mask;

  /** Character picture switch. */
  final boolean character;

  /** Size of the edited image. */
  final int width;

  /**
   * Expand repeat counts before editing.
   *
   * @param raw quoted picture contents without delimiters
   */
  Picture(String raw) {
    StringBuilder result = new StringBuilder();
    Matcher m =
        Pattern.compile("(?:\\(([0-9]{1,4})\\))?(CR|DB|[^()])")
            .matcher(raw.toUpperCase(Locale.ROOT));
    for (int i = 0; i < raw.length(); ) {
      m.region(i, raw.length());
      if (!m.lookingAt()) throw new IllegalArgumentException("PL/I bad picture repetition");
      int n = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
      if (n < 1 || result.length() + n * m.group(2).length() > 1024)
        throw new IllegalArgumentException("PL/I picture size");
      result.append(m.group(2).repeat(n));
      i = m.end();
    }
    mask = result.toString();
    character = mask.matches(".*[XA].*");
    if (character
        ? !mask.matches("[XA9B0/., -]+")
        : !mask.matches("[9ZY*VBS+$/.,0TIRCE D-]+") || !mask.matches(".*[9ZY*TIR].*"))
      throw new IllegalArgumentException("PL/I unsupported picture " + mask);
    width = mask.replace("V", "").length();
  }

  /**
   * Convert a source value into its display representation.
   *
   * @param input plain or already edited input
   * @return padded character field or numeric display image
   */
  Object edit(Object input) {
    if (character) {
      String s = input.toString();
      if (s.length() == width) {
        StringBuilder plain = new StringBuilder();
        for (int i = 0; i < width; i++) {
          char c = mask.charAt(i);
          if ("AX9".indexOf(c) >= 0) plain.append(s.charAt(i));
          else if (s.charAt(i) != (c == 'B' ? ' ' : c))
            throw new IllegalArgumentException("PL/I bad picture insertion");
        }
        s = plain.toString();
      }
      int i = 0;
      StringBuilder out = new StringBuilder();
      for (char c : mask.toCharArray()) {
        if ("AX9".indexOf(c) < 0) {
          out.append(c == 'B' ? ' ' : c);
          continue;
        }
        char x = i < s.length() ? s.charAt(i++) : ' ';
        if (c == 'A' && !Character.isLetter(x) && x != ' ' || c == '9' && !Character.isDigit(x))
          throw new IllegalArgumentException("PL/I invalid character picture");
        out.append(x);
      }
      if (i < s.length()) throw new IllegalArgumentException("PL/I character picture overflow");
      return out.toString();
    }
    if (input instanceof String text && text.length() == width) {
      try {
        return parse(text);
      } catch (NumberFormatException ignored) {
      }
    }
    BigDecimal v = Arithmetic.decimal(input);
    int e = mask.indexOf('E');
    if (e < 0) return format(v, mask);
    String mantissa = mask.substring(0, e);
    int exp = v.signum() == 0 ? 0 : v.precision() - v.scale() - 1;
    Edited a = format(v.scaleByPowerOfTen(-exp), mantissa);
    Edited b = format(BigDecimal.valueOf(exp), mask.substring(e + 1));
    return new Edited(a.value.scaleByPowerOfTen(exp), a.text + "E" + b.text);
  }

  /**
   * Decode a numeric field and check it by formatting again.
   *
   * @param text previously formatted record field
   * @return validated and decoded image
   */
  Edited parse(String text) {
    if (mask.contains("E")) {
      int e = mask.indexOf('E');
      int marker = text.indexOf('E');
      if (marker < 0) throw new NumberFormatException("PL/I exponent missing");
      Edited mantissa = new Picture(mask.substring(0, e)).parse(text.substring(0, marker));
      Edited exp = new Picture(mask.substring(e + 1)).parse(text.substring(marker + 1));
      int shift = exp.value.intValueExact();
      if (Math.abs((long) shift) > 20000)
        throw new ArithmeticException("PL/I picture exponent range");
      return new Edited(mantissa.value.scaleByPowerOfTen(shift), text);
    }
    StringBuilder digits = new StringBuilder();
    int fraction = 0, j = 0;
    char drift = 0;
    for (char c : new char[] {'$', '+', '-', 'S'})
      if (mask.indexOf(c) >= 0 && mask.indexOf(c) != mask.lastIndexOf(c)) drift = c;
    boolean neg = false, after = false;
    for (int i = 0; i < mask.length(); i++) {
      char c = mask.charAt(i);
      if (c == 'V') {
        after = true;
        continue;
      }
      char x = text.charAt(j++);
      if (c == '.') after = true;
      if (x == '-' || text.endsWith("CR") || text.endsWith("DB")) neg = true;
      if (c == drift && Character.isDigit(x)) {
        digits.append(x);
        if (after) fraction++;
      }
      if ("9ZY*TIR".indexOf(c) >= 0) {
        int n = "}JKLMNOPQR".indexOf(x);
        if (n >= 0) neg = true;
        else n = "{ABCDEFGHI".indexOf(x);
        if (n < 0) n = Character.isDigit(x) ? x - '0' : 0;
        digits.append(n);
        if (after) fraction++;
      }
    }
    BigDecimal value = new BigDecimal(new BigInteger(digits.toString()), fraction);
    Edited r = format(neg ? value.negate() : value, mask);
    if (!r.text.equals(text)) throw new NumberFormatException("PL/I invalid picture image");
    return r;
  }

  /**
   * Render one fixed point section of the picture.
   *
   * @param v decimal value
   * @param pattern numeric or exponent part of a picture
   * @return edited value with sign, suppression and insertion
   */
  static Edited format(BigDecimal v, String pattern) {
    String suffix =
        pattern.endsWith("CR") || pattern.endsWith("DB")
            ? pattern.substring(pattern.length() - 2)
            : "";
    String m = pattern.substring(0, pattern.length() - suffix.length());
    char drift = 0;
    for (char c : new char[] {'$', '+', '-', 'S'})
      if (m.indexOf(c) >= 0 && m.indexOf(c) != m.lastIndexOf(c)) {
        drift = c;
        int first = m.indexOf(c);
        m = m.substring(0, first) + "~" + m.substring(first + 1).replace(c, 'Z');
        break;
      }
    int count = 0, scale = 0;
    boolean after = false;
    for (char c : m.toCharArray()) {
      if (c == '.' || c == 'V') after = true;
      if ("9ZY*TIR".indexOf(c) >= 0) {
        count++;
        if (after) scale++;
      }
    }
    BigDecimal y = v.setScale(scale, RoundingMode.DOWN);
    String d = y.unscaledValue().abs().toString();
    if (count == 0 || d.length() > count) throw new ArithmeticException("PL/I picture overflow");
    d = "0".repeat(count - d.length()) + d;
    boolean neg = y.signum() < 0, shown = false;
    StringBuilder out = new StringBuilder();
    int i = 0, slot = -1;
    for (char c : m.toCharArray()) {
      if (c == 'V') continue;
      char x = c;
      if ("9ZY*TIR".indexOf(c) >= 0) {
        x = d.charAt(i++);
        if (x == '0' && ((!shown && "Z*".indexOf(c) >= 0) || c == 'Y')) x = c == '*' ? '*' : ' ';
        else {
          shown = true;
          if (c == 'T' || c == 'R' && neg || c == 'I' && !neg)
            x = (neg ? "}JKLMNOPQR" : "{ABCDEFGHI").charAt(x - '0');
        }
      } else if (c == 'B' || c == '~') x = ' ';
      else if (c == ',' && !shown) x = m.contains("*") ? '*' : ' ';
      else if (c == '-' || c == '+' || c == 'S') x = neg ? '-' : c == '-' ? ' ' : '+';
      else if (c == 'C' || c == 'D') throw new IllegalArgumentException("PL/I invalid CR/DB");
      if (drift != 0 && !shown && x == ' ') slot = out.length();
      out.append(x);
    }
    if (slot >= 0) out.setCharAt(slot, drift == '$' ? '$' : neg ? '-' : drift == '-' ? ' ' : '+');
    return new Edited(y, out + (neg ? suffix : " ".repeat(suffix.length())));
  }
}
