# Contracts

A contract is the authority for a wire format that another repository codes against. That repository cannot read this
one's types, so the contract owns the wire's fields, and their field tables belong in it. The types that write or
decode the wire implement it and do not restate it.

A capability's contract is one folder: a README, JSON Schemas for the machine-readable shape, and the fixtures, whose
conformance test in this repository discovers every fixture and registers its expected meaning (**T10**). Another
repository keeps a generated copy of a folder's schemas and fixtures, never a hand-edited one (**F2**). The inference
capabilities are under [`inference/`](inference/README.md).

A contract change lands as one change: the README, the schemas, the fixtures, and their registered cases change
together, so the contract never describes a wire the fixtures do not exercise.
