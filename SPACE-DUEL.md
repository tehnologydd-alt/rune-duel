# Space Duel — v0.1.0
Independent Android package com.tehnologydd.spaceduel. The Rune Duel main branch is untouched. First playable prototype: native OpenGL ES 2.0 scene, modular beveled ships, engines, turrets, cockpit HUD, optional external camera, nine-slot turn-based combo, eight weapons/support systems, enemy AI and battle journal. Geometry and lighting are real time. Nebula and planet materials are procedural approximations, not yet the final approved artwork. No external textures or network services in this initial build. APK is debug signed; stable release signing is not set up. Device visual validation still required.
Build: gradle :space:testDebugUnitTest :space:assembleDebug


v0.1.1: lofted hull, swept wing modules, engine nozzle rings, segmented armor, local procedural metal surface, corrected nonuniform normal lighting, procedural planet land/clouds and deeper starfield. Independent weapon effects, turret recoil, shield feedback and battle damage wear; cockpit instrumentation refinement. Existing battle rules unchanged. Realistic image textures and permanent release signing remain future work; device review pending.


v0.1.2: approved cockpit concept used as layout reference. Cached perspective canopy and dashboard art, layered metal beams, instrument displays and light strips. Added a 512px generated metal bitmap bound to real 3D geometry, wider armored fuselage, side modules and a three-quarter enemy silhouette. Corrected undefined negative-base sky shader pow, stabilized hash and used radial sphere normals. Implemented approximation of concept, not a pixel-identical imported illustration. Device visual review and permanent signing pending.
