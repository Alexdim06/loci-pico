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

enum class Look { OWN, AMBER, STONE }

/** Makes a model glow or turn to stone and puts its own materials back afterwards. Global: replacing a ModelComponent frees its scoped mesh and materials. */
class Skin(root: Entity) {
    private val meshes = ArrayList<Pair<Entity, List<Material>>>().also { collect(root, it) }
    private var look = Look.OWN

    private fun collect(e: Entity, out: MutableList<Pair<Entity, List<Material>>>) {
        e.components[ModelComponent::class.java]?.let { it.mesh.toGlobal(); out += e to it.materials.onEach { m -> m.toGlobal() }.toList() }
        e.getChildren().forEach { collect(it, out) }
    }

    fun set(value: Look) {
        if (value == look) return
        look = value
        for ((e, own) in meshes) {
            val mesh = e.components[ModelComponent::class.java]!!.mesh
            e.components.set(ModelComponent(mesh, when (value) { Look.OWN -> own.toTypedArray(); Look.AMBER -> Array<Material>(own.size) { amber }; Look.STONE -> Array<Material>(own.size) { stone } }))
        }
    }

    private companion object {
        val amber by lazy { paint(Color4(1f, 0.66f, 0.12f, 1f), Color4(0.45f, 0.24f, 0.02f, 1f), 0.45f) }
        val stone by lazy { paint(Color4(0.13f, 0.14f, 0.17f, 1f), Color4(0.012f, 0.013f, 0.02f, 1f), 0.45f) } // dark basalt: a mid grey vanished against a grey bed
        fun paint(base: Color4, light: Color4, rough: Float) = PhysicallyBasedMaterial.create().apply {
            setBaseColor(base); setEmissiveColor(light); setMetallic(0f); setRoughness(rough); toGlobal()
        }
    }
}
