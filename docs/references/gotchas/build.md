# Gotchas: Build and Mixins

Dependencies, Gradle, and reaching into vanilla code.
The [index](README.md) has the one-line version of each.

---

## P4 — Reach non-public Minecraft methods with an `@Invoker` mixin

An `@Invoker` is the supported route to a private or protected vanilla method.

**The wrapper must not share the vanilla method's signature.** A same-signature wrapper re-dispatches virtually and
recurses until the stack overflows. Give it a distinct name.

## P5 — Dagger needs `javax.inject` on the runtime classpath, permanently

`dagger.internal.Provider` extends `javax.inject.Provider`, so the package must resolve at runtime no matter how modern
the rest of the graph is. Migrating to `jakarta.inject` does not remove the requirement and cannot resolve the JPMS
module collision that follows from shipping both. Both packages must resolve, and the `javax.inject` coordinate must
deduplicate to a single canonical artifact.

## P6 — ModDevGradle's `jarJar` fails on manifest-less jars

Some artifacts ship without a `MANIFEST.MF`, which the `jarJar` task NPEs on. The repair is a `buildSrc` artifact
transform that supplies one. Expect to extend it when adding a dependency that gets jarJar'd.

## P7 — Pin the Gradle daemon's JDK

The Gradle version in use does not run on the newest JDKs. The toolchain is pinned deliberately; changing it is a build
migration, not a version bump.
