package com.gideon.bridge

import android.content.Context
import android.graphics.Color
import io.github.sceneview.SceneView
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.math.Position
import io.github.sceneview.node.LightNode
import io.github.sceneview.node.SphereNode
import com.google.android.filament.EntityManager

// ================================================================
// Phase Eight, real 3D — the actual starfield.
// ----------------------------------------------------------------
// Replaces GideonLivingBackground's flat drawStarfield() (stars drawn
// smaller to fake distance). This is real depth: each star has an
// actual z position in 3D space, projected through a real camera —
// farther stars look smaller and dimmer because of genuine
// perspective, not because their size was manually scaled down.
//
// Deliberately static and untinted by CoreState for this first pass —
// dynamic light color changes are an unverified API on this pinned
// SceneView version (2.2.1), and after several rounds of guessing
// wrong on Node constructors already, this isn't the moment to guess
// at a fourth one. Mood tinting stays owned by GideonLivingBackground
// (fog/light distortion), which still renders on top of this layer.
// Every API call here matches exactly what already rendered
// correctly on-device in SceneTestActivity — nothing new/unverified.
// ================================================================
object GideonStarfield3D {

    fun populate(sceneView: SceneView, context: Context) {
        val materialLoader = MaterialLoader(sceneView.engine, context)

        val light = LightNode(
            engine = sceneView.engine,
            entity = EntityManager.get().create()
        ).apply {
            intensity = 80_000f
            position = Position(x = 0f, y = 2f, z = 2f)
        }
        sceneView.addChildNode(light)

        val rng = kotlin.random.Random(42)
        val starMaterial = materialLoader.createColorInstance(
            color = Color.parseColor("#CFE0FF")
        )
        val starCount = 80
        repeat(starCount) {
            val x = (rng.nextFloat() - 0.5f) * 6f
            val y = (rng.nextFloat() - 0.5f) * 4f
            val z = -1f - rng.nextFloat() * 6f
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
    }
}
