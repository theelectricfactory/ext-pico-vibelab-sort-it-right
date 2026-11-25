package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EnvironmentLightingSettingsComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial

/*
 * What every delivered model needs after loading, because the SDK reads glTF's core PBR
 * (metallic/roughness) but none of the extensions the exports use for glass:
 * `KHR_materials_transmission`, `KHR_materials_ior` (and `KHR_materials_clearcoat`, `_sheen`).
 * Left alone, glass and clear plastic would render opaque, so they are switched to alpha blending —
 * the SDK's way of doing glass — by material name.
 *
 * The lasting fix is on the 3D side: export glass with `alphaMode: BLEND` and alpha in the base colour.
 */

/**
 * See-through materials, by name across the delivered models, and how see-through each should be.
 * Only the plastics' bottle (`becomes_plastics.glb`) needs it today: the pile's glass is already
 * exported as `alphaMode: BLEND` (`Atlas_Transparente`).
 */
private val SEE_THROUGH = mapOf("PET" to 0.4f)

/**
 * How much of the room's light a model takes. In a Mixed stage the system lights PBR materials from
 * the real room; a little more of it makes the metals read as metal rather than grey. The setting is
 * per entity, so every mesh gets it.
 */
private const val ROOM_LIGHT = 1.3f

/** Switches glass to blending and gives every mesh more of the room's light. */
internal fun adaptMaterials(root: Entity) {
    fun visit(e: Entity) {
        e.components[ModelComponent::class.java]?.let { model ->
            e.components.set(EnvironmentLightingSettingsComponent(ROOM_LIGHT))
            for (slot in 0 until model.materials.size) {
                val material = model.materials[slot] as? PhysicallyBasedMaterial ?: continue
                val opacity = SEE_THROUGH[material.getName()] ?: continue
                material.setBlendingMode(BlendingMode.TRANSPARENT)
                material.setOpacity(opacity)
                material.setRoughness(minOf(material.getRoughness(), 0.05f))
                model.materials[slot] = material
            }
        }
        e.getChildren().forEach(::visit)
    }
    visit(root)
}
