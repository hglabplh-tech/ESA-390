"""Repair the recovered phase 50 FOR instruction templates, after input hashes have been checked."""
from pathlib import Path
import sys

source = Path(sys.argv[1])
cards = source.read_text(encoding="utf-8").splitlines()
# MVC and STH write both bytes of the displacement, clearing the base nibble.
# Restore R10 (activation), R12 (address table) or R15 (branch base).
templates = {
    308: ("CP45H", "A"), 339: ("CP45XA", "A"), 391: ("CP45XL", "A"),
    450: ("CP47I", "A"), 527: ("CP47ZA", "F"), 528: ("CP47ZC", "A"),
    534: ("CP47ZE", "A"), 594: ("CP47ZQ", "A"), 696: ("CP49D", "A"),
    724: ("CP49K", "C"), 738: ("CP49N", "C"), 857: ("CP81R", "A"),
}
out = []
for number, card in enumerate(cards, 1):
    # The extra instructions push the group's last data beyond a 12-bit displacement.
    if number == 58:
        out.extend(["         DROP   R12", "         USING  CP40,R12"])
    if "SCPTAB+4*6 " in card:
        card = card.replace("SCPTAB+4*6 ", "SCPTAB+4*40").replace("R12 -> CP6 ", "R12 -> CP40")
    if number == 1204:
        # Keep the original bytes of the CP81 scratch word (X'5860C020').
        card = "CP81YR   DC     X'5860C020'".ljust(72) + card[72:]
    out.append(card)
    if number in templates:
        label, base = templates[number]
        assert label + "+2" in card
        out.append(f"         OI     {label}+2,X'{base}0'")
source.write_text("\n".join(out) + "\n", encoding="utf-8")

# A return from the arithmetic generator also re-establishes the FOR base.
other = source.with_name("IEX50004.asm")
cards = other.read_text(encoding="utf-8").splitlines()
assert "SCPTAB+4*6 " in cards[134]
cards[134] = cards[134].replace("4*6 ", "4*40").replace("-> CP6 ", "-> CP40")
other.write_text("\n".join(cards) + "\n", encoding="utf-8")
