# Guardian visual target

Use the supplied original 2D stone guardian as the visual acceptance target: aged carved granite, layered broad shoulders, pointed shield, severe humanoid stone face, blue recessed runes, and credible weight. Do not confuse a successful APK build with visual acceptance.

Pass 1: silhouette, face, layered chest and shoulder stone, pointed shield, blue rune geometry. Preserve the existing hammer assembly, socket, hand and all joint transforms. Remaining: detailed organic fracture and trim sculpt, engraved rune surfaces, material and lighting adjustment against on-device screenshots. The original 2D sprite remains unchanged.

Pass 2: synchronized fracture color/normal/emissive maps and a thinner shield diamond rune; original weapon assembly and animation unchanged. Visual acceptance remains pending.

Pass 3: screenshot review — excessive repeated fractures, dark legs, segmented chest, broad weapon lamp. Reduce crack contrast and emission coverage, lighten slate, revise chest layering, add hammer and shield trim and guardian-only fill. These are incremental procedural changes, not a replacement for a professional artist-authored sculpt. On-device visual acceptance pending.

Experimental original-art projection: at Android load, project head_idle, torso_front and shield from the installed ArtPack onto frontal faces in each local rig region; keep procedural UV/material on the rear and sides. No source files, bones or weapon transforms are altered. On-screen count shows actual successful regions. Source artwork is not bundled in the repository, so visual testing requires the existing installed art pack. This is not a full UV bake or a replacement sculpt.

Projection correction (v0.10.5): reject near-black/transparent source pixels, recover shadow colors conservatively, encode opaque RGB PNG, constrain projected triangles to the sprite, use KHR_materials_unlit on projected faces, add diffuse environment lighting for remaining guardian PBR surfaces, and synchronize uploads before releasing source data. Actual cause of the black silhouette is not yet established on-device; verify the resulting rendering before visual acceptance.

Recovery v0.10.6: device screenshots show black silhouette and disappearing projected surfaces with the v0.10.4–0.10.5 runtime GLB rewrite. Restore Guardian3D.kt and BattleScene.kt exactly from v0.10.3 (last intact renderer). Preserve the current sculpted build-time meshes, artwork pack and player data. Remove the failed runtime projection and its narrow tests from the active tree; source remains in Git history. No further renderer experiment until the actual original sprite pack can be examined and UV mapping/texture baking validated independently. The precise device-level cause has not been established; CI alone is not visual acceptance.

Offline original artwork bake v0.10.7: actual RGB color and emission atlases prepared from RuneDuel-Runtime-Art-v2.zip, 16 padded regions, 1024x1024. The split binary archive is checksum validated. Build-time GLB changes only selected mesh UV accessors/material references; position/normal accessors, triangle counts, hierarchy and weapon transforms are preserved. No Android renderer changes. Rear views where no original artwork exists reuse nearest related art; this is a first UV pass, not a professional sculpt or visual acceptance.
