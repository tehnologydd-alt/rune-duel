# Rune Duel — reusable spatial rig library

Baseline: v0.8.9 (approved v0.8.7 rigs plus small guardian hammer-arm clearance adjustment).
The original v0.8.7 source is pinned at commit c1ed949d4384041b9fe166726ddb86835c0c56fa.
Branch `rig-baseline-v0.8.9` is the frozen source baseline before final art.

## Templates

| Export | Animated joints | Intended use | Procedural animation source |
|---|---:|---|---|
| Humanoid_Base_Rig.gltf | 14 | Grounded humanoids, knights, golems, skeletons | GuardianGait.kt |
| Hovering_Mage_Rig.gltf | 11 | Floating humanoids, spirits, mages | WitchFlight.kt |
| Quadruped_Dragon_Rig.gltf | 25 | Four-legged creatures, reptiles, optional wings | DragonGait.kt |

Each exported glTF contains an unskinned hierarchical node rig, its initial pose and five sampled clips (Idle, Locomotion, Attack, Guard, Hit) at approximately 30 samples per second. Root translation and yaw are retained to preserve stance contacts. The clips are preview intervals, not guaranteed seamless loops. The runtime motion is procedural and remains authoritative. These are not Blender armatures or weighted meshes: new artwork must be bound to the joints or retargeted in a DCC tool, and proportions/anchors calibrated. Rigid model parts may directly use the same node names. For smooth skinning a new mesh, armature and weights are required.

## Coordinate and attachment contract

- Y up, Z toward player, local -Y follows a bone; column-major matrices.
- Animated node names use the `RDJ_` prefix. Parent relationships are defined in SpatialHierarchy.kt. Names and ancestry must remain consistent with the runtime.
- WeaponGrip3.kt defines exact hammer/staff offsets, orientations and cast anchors. Guardian shield uses the right forearm, witch shield uses right hand, dragon casts from the mouth. Model-specific anchor dimensions must be recalibrated when proportions change.
- Do not reuse guardian foot lengths on a creature with different proportions without adjusting the IK solver. The hovering rig does not contain legs. For wingless quadrupeds omit visual wing geometry while retaining required joint nodes or adapt the runtime schema.
- All three reference GLBs, Kotlin motion sources and generated glTF files are included in the CI artifact `rune-duel-rig-library`.
- Before replacing any model, run scripts/check_3d_rigs.py and the spatial regression tests. Then verify it on a phone.

## Export

Run `gradle :app:testDebugUnitTest` from the repository root.
RigTemplateExportTest writes the three files under app/build/rig-library.
CI packages them together with original reference models and source files.
The final art phase must not modify this frozen baseline; work continues on main.
