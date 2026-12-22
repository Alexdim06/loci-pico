package io.github.alexdim06.loci.content

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import kotlinx.coroutines.CancellationException

/** Parts of the 3D heart, one file each so the part a question asks about can glow. Built by tools/make_models.py. */
val HEART_PARTS = listOf("right_atrium", "tricuspid", "right_ventricle", "lungs", "left_atrium", "mitral", "left_ventricle", "aorta", "sa_node")

/** Bundled GLB models by file name without extension: "<roomId>_<conceptId>" and "heart_<conceptId>". */
class Models(context: Context) {
    private val names = context.assets.list("models").orEmpty().map { it.removeSuffix(".glb") }
    private val loaded = mutableStateMapOf<String, Entity>() // observed by panels: a model that failed to load does not count
    operator fun contains(name: String) = name in loaded
    operator fun get(name: String): Entity? = loaded[name]

    /** A model that fails to load is skipped: the scene then keeps the plain marker shape. */
    suspend fun load(group: String) = names.filter { it.startsWith("${group}_") && it !in loaded }.forEach { n ->
        runCatching { Entity.loadSuspend("asset://models/$n.glb") }
            .onSuccess { loaded[n] = it }.onFailure { if (it is CancellationException) throw it; android.util.Log.w("Loci", "model $n", it) }
    }
}

/** Makes one heart part glow and puts its own materials back afterwards. Global: replacing a ModelComponent frees its scoped mesh and materials. */
class Glow(root: Entity) {
    private val meshes = ArrayList<Pair<Entity, List<Material>>>().also { collect(root, it) }
    private val amber = PhysicallyBasedMaterial.create().apply {
        setBaseColor(Color4(1f, 0.66f, 0.12f, 1f)); setEmissiveColor(Color4(0.45f, 0.24f, 0.02f, 1f)); setMetallic(0f); setRoughness(0.45f); toGlobal()
    }
    private var on = false

    private fun collect(e: Entity, out: MutableList<Pair<Entity, List<Material>>>) {
        e.components[ModelComponent::class.java]?.let { it.mesh.toGlobal(); out += e to it.materials.onEach { m -> m.toGlobal() }.toList() }
        e.getChildren().forEach { collect(it, out) }
    }

    fun set(value: Boolean) {
        if (value == on) return
        on = value
        for ((e, own) in meshes) {
            val mesh = e.components[ModelComponent::class.java]!!.mesh
            e.components.set(ModelComponent(mesh, if (value) Array<Material>(own.size) { amber } else own.toTypedArray()))
        }
    }
}
