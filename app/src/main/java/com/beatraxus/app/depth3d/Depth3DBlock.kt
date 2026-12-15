package com.beatraxus.app.depth3d

/** Why AI 3D is switched on but the video is drawn as it is. The sheet turns each into a message. */
enum class Depth3DBlock {
    NONE,
    /** HDR and Dolby Vision go straight to the screen; the effect pipeline would damage them. */
    HDR,
    /** The FPS Booster draws the video itself and cannot share the picture with AI 3D yet. */
    FPS_BOOSTER,
    /** The player was built for the booster; the video has to be opened again before effects can draw. */
    REPLAY
}
