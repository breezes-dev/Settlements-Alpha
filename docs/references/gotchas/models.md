# Gotchas: Blockbench Models

Where a model exported from Blockbench differs from what the editor shows.
The [index](README.md) has the one-line version of each.

---

## P15 — A Blockbench group's origin exports as its bone's offset

Moving a group's origin re-pivots the rig in Blockbench and moves the **bone** in the export, leaving that group's
geometry standing off the origin it is drawn at by exactly the distance the pivot moved. The model still renders where
it did, so the export looks correct from every angle that does not rotate it.

**A rotation applied at the draw origin therefore swings the model around a point that far away** rather than turning it
about the pivot that was chosen. Nothing reports the discrepancy, and the severity scales with the correction: nudging a
pivot slightly still looks roughly right, while moving it the length of the model makes the rotation orbit a point out
in space — which presents as a socket or placement fault, since the pivot is the one thing that was just made correct.

Rotate about an offset the model reports from its own baked root bone instead of about the draw origin. Derive that
offset from the bone rather than restating it as a literal: a hand-copied copy is invalidated by the next export, and
invalidated specifically by whoever is re-pivoting the rig, who has no reason to look for it (**F1**).

## P29 — Entity-model space is Blockbench's frame turned half a turn about z

The Java export negates x and runs y down from 24 (**P15** covers the offsets). Negating two axes is a half turn about
z, so **a turn about y or x driven from code goes the opposite way in the model**, while a turn about z keeps its sign,
and faces keep their winding. A bone posed from code with Blockbench's angles swings the wrong way, and only when it
moves.

Negate yaw and pitch, but not roll, when converting an angle from Blockbench's frame into a `ModelPart`'s rotation.
