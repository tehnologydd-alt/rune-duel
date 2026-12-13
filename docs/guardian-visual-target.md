# Guardian visual target

Use the supplied original 2D stone guardian as the visual acceptance target: aged carved granite, layered broad shoulders, pointed shield, severe humanoid stone face, blue recessed runes, and credible weight. Do not confuse a successful APK build with visual acceptance.

Pass 1: silhouette, face, layered chest and shoulder stone, pointed shield, blue rune geometry. Preserve the existing hammer assembly, socket, hand and all joint transforms. Remaining: detailed organic fracture and trim sculpt, engraved rune surfaces, material and lighting adjustment against on-device screenshots. The original 2D sprite remains unchanged.

Pass 2: synchronized fracture color/normal/emissive maps and a thinner shield diamond rune; original weapon assembly and animation unchanged. Visual acceptance remains pending.

Pass 3: screenshot review — excessive repeated fractures, dark legs, segmented chest, broad weapon lamp. Reduce crack contrast and emission coverage, lighten slate, revise chest layering, add hammer and shield trim and guardian-only fill. These are incremental procedural changes, not a replacement for a professional artist-authored sculpt. On-device visual acceptance pending.

Experimental original-art projection: at Android load, project head_idle, torso_front and shield from the installed ArtPack onto frontal faces in each local rig region; keep procedural UV/material on the rear and sides. No source files, bones or weapon transforms are altered. On-screen count shows actual successful regions. Source artwork is not bundled in the repository, so visual testing requires the existing installed art pack. This is not a full UV bake or a replacement sculpt.

Projection correction (v0.10.5): reject near-black/transparent source pixels, recover shadow colors conservatively, encode opaque RGB PNG, constrain projected triangles to the sprite, use KHR_materials_unlit on projected faces, add diffuse environment lighting for remaining guardian PBR surfaces, and synchronize uploads before releasing source data. Actual cause of the black silhouette is not yet established on-device; verify the resulting rendering before visual acceptance.
