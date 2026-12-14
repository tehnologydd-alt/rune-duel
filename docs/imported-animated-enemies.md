# Imported animated enemies (staging)

The renderer supports optional native glTF skins with embedded clips. Add the two binary files generated from the supplied AI models at:

- app/src/main/assets/models/witch_rigged.glb
- app/src/main/assets/models/dragon_rigged.glb

The current procedural models remain the default if the files are absent. The guardian is unchanged. Gradle copies the optional files into generated assets. Required names: idle, walk, attack, cast, guard, hit, death. Additional dragon roar/fly clips are embedded but not yet triggered by combat states.

The imported models require an Android visual test, in particular staff grip, deformation at wing joints and calibration of the existing 2D magic effect sockets against the new skeleton. Do not label an APK as using the imported characters unless both files were actually installed and the build tested.
