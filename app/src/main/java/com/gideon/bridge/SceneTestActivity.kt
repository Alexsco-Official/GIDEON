package com.gideon.bridge

import android.graphics.Color
import android.os.Bundle
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.android.filament.EntityManager
import io.github.sceneview.SceneView
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.math.Position
import io.github.sceneview.node.LightNode
import io.github.sceneview.node.SphereNode

// ================================================================
// TEMPORARY, ISOLATED TEST — not wired into the real app anywhere.
// ----------------------------------------------------------------
// Has its own MAIN/LAUNCHER entry in the manifest so it shows up as
// its own icon on the home screen, completely separate from Gideon
// itself.
//
// Step 2: many stars at real varying depth (actual z-position in 3D
// space, not simulated via size like the Canvas version), still
// static — no camera movement, no per-frame animation yet. Both of
// those touch APIs (CameraNode, live position mutation on existing
// nodes) that haven't been confirmed working on this exact pinned
// version, unlike everything used below, which already rendered
// correctly on-device in step 1. Motion is the next increment once
// this one is confirmed.
//
// Every API used here was checked against real sources rather than
// guessed — but SceneView itself is a moving target: it rewrote into
// a completely different Compose-only library at v3.0+ (different
// repo even: sceneview/sceneview, vs the classic View-based era at
// SceneView/sceneview-android where our pinned 2.2.1 actually lives).
// Two real, confirmed-by-compiler API differences found along the
// way: LightNode's `entity` param has no default at 2.2.1 (fixed by
// passing one explicitly via Filament's own EntityManager), while
// SphereNode — a GeometryNode subclass, different lineage — doesn't
// expose `entity` as a parameter at all; it's built internally.
//
// Once the full pipeline is confirmed, delete this file and its
// manifest entry — it's scaffolding, not a feature.
// ================================================================
class SceneTestActivity : AppCompatActivity() {

    private lateinit var sceneView: SceneView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sceneView = SceneView(this)
        val materialLoader = MaterialLoader(sceneView.engine, this)

        val light = LightNode(
            engine = sceneView.engine,
            entity = EntityManager.get().create()
        ).apply {
            intensity = 80_000f
            position = Position(x = 0f, y = 2f, z = 2f)
        }
        sceneView.addChildNode(light)

        // Real 3D depth: each star gets its own z position spread
        // across a real depth range, not a size trick faking it.
        // Fixed seed so the field is reproducible between builds
        // while testing, same reasoning as the deterministic
        // pseudo-random placement already used in MemoryUniverseView.
        val rng = kotlin.random.Random(42)
        val starMaterial = materialLoader.createColorInstance(
            color = Color.parseColor("#CFE0FF")
        )
        val starCount = 80
        repeat(starCount) {
            val x = (rng.nextFloat() - 0.5f) * 6f   // -3..3
            val y = (rng.nextFloat() - 0.5f) * 4f   // -2..2
            val z = -1f - rng.nextFloat() * 6f      // -1..-7 (into the screen)
            val radius = 0.02f + rng.nextFloat() * 0.05f

            val star = SphereNode(
                engine = sceneView.engine,
                radius = radius,
                materialInstance = starMaterial
            ).apply {
                position = Position(x = x, y = y, z = z)
            }
            sceneView.addChildNode(star)
        }

        setContentView(FrameLayout(this).apply {
            addView(sceneView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
        })
    }
}
