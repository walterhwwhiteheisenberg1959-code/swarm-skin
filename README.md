# Swarm Skin (Fabric, Minecraft 1.21.1)

Press **V** and your body breaks apart into a floating swarm of voxels, one cube per pixel of your
skin. A wave runs up your body from the feet; press V again and it pulls back together.

This is an original, clean-room take on the idea. Client-side only: it works on any server, but
only you see your own swarm.

## What's in version 0.1
- V toggles the swarm (rebindable under Options > Controls > Swarm Skin)
- Every skin pixel becomes a voxel, including the second layer (hat, jacket, sleeves, pants)
- Slim and wide arms
- Uses the real skin texture and vanilla lighting, so colors match the normal model
- Keeps vanilla animations (walking, sneaking, swimming...) because it hooks the posed model
- Voxels float apart while idle and lag behind when you sprint or jump
- Armor, held items and capes still render normally (as regular models)

## Build
Requires JDK 21.

    ./gradlew build        # jar ends up in build/libs/swarmskin-0.1.0.jar
    ./gradlew runClient    # launch a dev client to test

Install the jar in your mods folder with Fabric Loader 0.16+ and Fabric API for 1.21.1.

## Layout
- `SwarmSkinClient` - keybind + tick hook
- `SwarmState` - on/off, wave progress, smoothed velocity, "which player is being drawn"
- `SkinVoxels` - builds the voxels from the skin layout and draws them
- `mixin/LivingEntityRendererMixin` - marks which player is being rendered
- `mixin/AnimalModelMixin` - swaps the player model's boxes for voxels

## Not done yet (ideas for next steps)
Fall splash, transfer/teleport, cube form, squeezing through bars, slime climbing, block / water /
mob disguises, the boat, and seeing other players' swarms (needs networking).
