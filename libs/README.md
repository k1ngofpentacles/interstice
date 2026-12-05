Put the jars this mod compiles against here. They are compile-only and gitignored; never commit them.

Required:
- `thaumaturge-1.21.1-NeoForge-1.1.1.jar` (All Rights Reserved). Already in the moving castle pack's `mods` folder.
- `castlelib-0.8.4-neoforge-1.21.1-0.8.4.jar` (Castle Lib, built from `mods/castle-lib`; newest build is fine).
- `Botania-Revived-1.21.1-2.0.4-NeoForge.jar` (Botania Revived 2.0.4, compile-only: the floating and potted Forbidden Magic flowers; copy from `mods/forbidden-magic-thaumaturge/libs`).
- `thaumichorizons-0.13.0-neoforge-1.21.1-0.13.0.jar` (our Thaumic Horizons port, MIT, compile-only: the Tenancy group in `ports/horizons` uses its `api.vat.PlayerRituals` and `api.SoulRebirthEvent`; copy from `mods/thaumic-horizons/build/libs`).
- `gadomancy-0.18.0-neoforge-1.21.1-0.18.0.jar` (our Gadomancy port, LGPL-3.0-or-later, compile-only: `ports/gadomancy` uses its `jar.*` and `familiar.FamiliarController` (Upkeep hook); copy from `mods/gadomancy/build/libs`).
- `thaumicconcilium-0.43.0-neoforge-1.21.1-0.43.0.jar` (our Thaumic Concilium port, compile-only: `ports/concilium` (fae companion, Tally Knot, caravan, Crimson Dagger raise/stun/Bleed/Stunned/self-cut); copy from `mods/thaumic-concilium/build/libs`).
- `neovitae-1.21.1-1.1.54.jar` (Neo Vitae, MIT, compile-only: the Crimson Dagger's self-cut, `NeoVitaeCut`).
- `sable-neoforge-1.21.1-2.0.6.jar` and `sable-companion-common-1.21.1-1.6.0.jar` (Sable, compile-only: the Fluxbrain
  band finds a heart's ship through `fluxbrain/body/SableLink`, reached only when Sable is loaded; copy from
  `mods/castle-lib/libs`).
- `geckolib-neoforge-1.21.1-4.9.3.jar` (GeckoLib, MIT, compile-only: needed on the classpath by Neo Vitae's classes).
- `dev.eriksonn.aeronautics.aeronautics-neoforge-1.21.1-1.3.3.jar` and `create-1.21.1-6.0.10.jar` (Create Aeronautics, compile-only: the Flux Gland lift source `fluxbrain/gland/aero/FluxGlandLift` implements its `BlockEntityLiftingGasProvider`, reached only when `aeronautics` is loaded; the Aeronautics jar is the inner jar of the pack's `create-aeronautics-bundled-1.21.1-1.3.3.jar` (`META-INF/jarjar`), Create from `mods/castle-lib/libs`).
- `Registrate-MC1.21-1.3.0+67.jar` (inner jar of Create's jarjar) and `ponder-neoforge-1.0.82+mc1.21.1.jar` (holds Catnip; from `mods/castle-lib/libs`): Aeronautics' config and gas-type entries name their classes, compile-only.
