package com.example.gl

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interleaved vertex mesh for lit 3D geometry:
 * 9 floats per vertex = [x, y, z, nx, ny, nz, r, g, b]
 */
class LitMesh(val buffer: FloatBuffer, val vertexCount: Int) {
    companion object {
        const val STRIDE_FLOATS = 9
        const val STRIDE_BYTES = STRIDE_FLOATS * 4
    }
}

/**
 * Interleaved vertex mesh for unlit alpha-blended geometry:
 * 7 floats per vertex = [x, y, z, r, g, b, a]
 */
class UnlitMesh(val buffer: FloatBuffer, val vertexCount: Int) {
    companion object {
        const val STRIDE_FLOATS = 7
        const val STRIDE_BYTES = STRIDE_FLOATS * 4
    }
}

/**
 * Procedural builder for lit 3D meshes with flat-faceted crisp normals.
 */
class LitMeshBuilder(initialFloats: Int = 4096) {
    private var data = FloatArray(initialFloats)
    private var count = 0

    private fun ensure(extra: Int) {
        if (count + extra > data.size) {
            var next = data.size * 2
            while (next < count + extra) next *= 2
            data = data.copyOf(next)
        }
    }

    fun tri(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        r: Float, g: Float, b: Float
    ) {
        val ux = x2 - x1; val uy = y2 - y1; val uz = z2 - z1
        val vx = x3 - x1; val vy = y3 - y1; val vz = z3 - z1
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len > 1e-6f) { nx /= len; ny /= len; nz /= len } else { nx = 0f; ny = 1f; nz = 0f }

        ensure(27)
        push(x1, y1, z1, nx, ny, nz, r, g, b)
        push(x2, y2, z2, nx, ny, nz, r, g, b)
        push(x3, y3, z3, nx, ny, nz, r, g, b)
    }

    fun quad(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        x4: Float, y4: Float, z4: Float,
        r: Float, g: Float, b: Float
    ) {
        tri(x1, y1, z1, x2, y2, z2, x3, y3, z3, r, g, b)
        tri(x1, y1, z1, x3, y3, z3, x4, y4, z4, r, g, b)
    }

    fun box(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz
        // Front (+Z)
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b)
        // Back (-Z)
        quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b)
        // Left (-X)
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b)
        // Right (+X)
        quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b)
        // Top (+Y)
        quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b)
        // Bottom (-Y)
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b)
    }

    /**
     * Tapered trapezoidal prism along Z (great for aerodynamic car cabins, hoods, and trunks).
     */
    fun taperedBox(
        yBottom: Float, yTop: Float,
        zBackBot: Float, zFrontBot: Float, wBot: Float,
        zBackTop: Float, zFrontTop: Float, wTop: Float,
        r: Float, g: Float, b: Float
    ) {
        val hb = wBot * 0.5f
        val ht = wTop * 0.5f
        // Front (-Z facing ahead in our coordinate system)
        quad(-hb, yBottom, zFrontBot, -ht, yTop, zFrontTop, ht, yTop, zFrontTop, hb, yBottom, zFrontBot, r, g, b)
        // Back (+Z facing camera)
        quad(hb, yBottom, zBackBot, ht, yTop, zBackTop, -ht, yTop, zBackTop, -hb, yBottom, zBackBot, r, g, b)
        // Left (-X)
        quad(-hb, yBottom, zBackBot, -ht, yTop, zBackTop, -ht, yTop, zFrontTop, -hb, yBottom, zFrontBot, r, g, b)
        // Right (+X)
        quad(hb, yBottom, zFrontBot, ht, yTop, zFrontTop, ht, yTop, zBackTop, hb, yBottom, zBackBot, r, g, b)
        // Top (+Y)
        quad(-ht, yTop, zBackTop, ht, yTop, zBackTop, ht, yTop, zFrontTop, -ht, yTop, zFrontTop, r, g, b)
        // Bottom (-Y)
        quad(-hb, yBottom, zFrontBot, hb, yBottom, zFrontBot, hb, yBottom, zBackBot, -hb, yBottom, zBackBot, r, g, b)
    }

    fun cylinderX(
        cx: Float, cy: Float, cz: Float,
        radius: Float, width: Float, segments: Int,
        r: Float, g: Float, b: Float
    ) {
        val hw = width * 0.5f
        val x0 = cx - hw
        val x1 = cx + hw
        val step = (Math.PI * 2.0 / segments).toFloat()
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val y0 = cy + cos(a0) * radius
            val z0 = cz + sin(a0) * radius
            val y1 = cy + cos(a1) * radius
            val z1 = cz + sin(a1) * radius
            // Tread
            quad(x0, y0, z0, x1, y0, z0, x1, y1, z1, x0, y1, z1, r, g, b)
            // Left cap
            tri(x0, cy, cz, x0, y0, z0, x0, y1, z1, r * 0.9f, g * 0.9f, b * 0.9f)
            // Right cap
            tri(x1, cy, cz, x1, y1, z1, x1, y0, z0, r * 0.9f, g * 0.9f, b * 0.9f)
        }
    }

    fun cylinderY(
        cx: Float, y0: Float, y1: Float, cz: Float,
        rBottom: Float, rTop: Float, segments: Int,
        r: Float, g: Float, b: Float
    ) {
        val step = (Math.PI * 2.0 / segments).toFloat()
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val bx0 = cx + c0 * rBottom; val bz0 = cz + s0 * rBottom
            val bx1 = cx + c1 * rBottom; val bz1 = cz + s1 * rBottom
            val tx0 = cx + c0 * rTop; val tz0 = cz + s0 * rTop
            val tx1 = cx + c1 * rTop; val tz1 = cz + s1 * rTop
            quad(bx0, y0, bz0, bx1, y0, bz1, tx1, y1, tz1, tx0, y1, tz0, r, g, b)
            if (rTop > 0.01f) {
                tri(cx, y1, cz, tx0, y1, tz0, tx1, y1, tz1, r, g, b)
            }
        }
    }

    private fun push(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        data[count++] = x
        data[count++] = y
        data[count++] = z
        data[count++] = nx
        data[count++] = ny
        data[count++] = nz
        data[count++] = r
        data[count++] = g
        data[count++] = b
    }

    fun build(): LitMesh {
        val buf = ByteBuffer.allocateDirect(count * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buf.put(data, 0, count)
        buf.position(0)
        return LitMesh(buf, count / LitMesh.STRIDE_FLOATS)
    }
}

/**
 * Library of procedural 3D meshes shared across frames.
 */
object GameMeshes {

    /**
     * Player car body split into paintable primary mesh + dark trim/glass/chrome mesh
     * so livery color swaps are instant zero-allocation tint changes!
     */
    class PlayerCarMeshes(
        val bodyMesh: LitMesh,       // receives selected paint color tint
        val trimMesh: LitMesh,       // carbon skirts, glass, exhausts, headlights
        val stripeMesh: LitMesh      // receives selected stripe accent tint
    )

    fun buildPlayerCar(style: Int): PlayerCarMeshes {
        val body = LitMeshBuilder()
        val trim = LitMeshBuilder()
        val stripe = LitMeshBuilder()

        val width = when (style) {
            1 -> 2.10f
            2 -> 2.16f
            else -> 1.98f
        }
        val length = when (style) {
            1 -> 4.35f
            2 -> 4.60f
            else -> 4.30f
        }
        val hz = length * 0.5f

        // Lower chassis body (white base so uTintColor multiplies cleanly)
        val deckY = if (style == 2) 0.72f else 0.78f
        body.taperedBox(
            yBottom = 0.28f, yTop = deckY,
            zBackBot = hz, zFrontBot = -hz, wBot = width,
            zBackTop = hz - 0.14f, zFrontTop = -hz + 0.34f, wTop = width - 0.10f,
            r = 1f, g = 1f, b = 1f
        )

        // Sculpted flared wheel-arch shoulders
        val fenderW = 0.28f
        val fenderX = width * 0.5f - 0.04f
        body.box(-fenderX, 0.52f, -hz + 0.95f, fenderW, 0.44f, 1.15f, 1f, 1f, 1f)
        body.box(fenderX, 0.52f, -hz + 0.95f, fenderW, 0.44f, 1.15f, 1f, 1f, 1f)
        body.box(-fenderX, 0.56f, hz - 0.95f, fenderW + 0.05f, 0.50f, 1.25f, 1f, 1f, 1f)
        body.box(fenderX, 0.56f, hz - 0.95f, fenderW + 0.05f, 0.50f, 1.25f, 1f, 1f, 1f)

        // Aerodynamic upper hood dome
        body.taperedBox(
            yBottom = deckY - 0.04f, yTop = deckY + 0.11f,
            zBackBot = -0.35f, zFrontBot = -hz + 0.25f, wBot = width - 0.44f,
            zBackTop = -0.45f, zFrontTop = -hz + 0.55f, wTop = width - 0.68f,
            r = 1f, g = 1f, b = 1f
        )

        // Cabin greenhouse / tinted panoramic glass
        val roofY = when (style) {
            2 -> 1.12f
            1 -> 1.20f
            else -> 1.24f
        }
        val cabZBack = if (style == 2) 1.05f else 1.20f
        val cabZFront = if (style == 2) -0.82f else -0.68f
        trim.taperedBox(
            yBottom = deckY - 0.02f, yTop = roofY,
            zBackBot = cabZBack, zFrontBot = cabZFront, wBot = width - 0.34f,
            zBackTop = 0.62f, zFrontTop = -0.18f, wTop = width - 0.68f,
            r = 0.08f, g = 0.12f, b = 0.18f
        )
        // Painted roof panel cap
        body.box(0f, roofY + 0.02f, 0.22f, width - 0.72f, 0.06f, 0.80f, 1f, 1f, 1f)

        // Racing center stripe along hood, roof, and rear deck
        stripe.box(0f, deckY + 0.115f, -1.18f, 0.34f, 0.025f, 1.35f, 1f, 1f, 1f)
        stripe.box(0f, roofY + 0.055f, 0.22f, 0.30f, 0.025f, 0.78f, 1f, 1f, 1f)
        stripe.box(0f, deckY + 0.02f, hz - 0.62f, 0.34f, 0.03f, 0.96f, 1f, 1f, 1f)

        // Rear GT Spoiler wing + twin pylons
        val wingY = if (style == 2) 1.16f else if (style == 1) 1.14f else 1.06f
        val wingW = if (style == 2) width + 0.18f else width + 0.06f
        val wingZ = hz - 0.16f
        trim.box(-0.48f, (deckY + wingY) * 0.5f, wingZ, 0.08f, wingY - deckY + 0.04f, 0.26f, 0.08f, 0.09f, 0.11f)
        trim.box(0.48f, (deckY + wingY) * 0.5f, wingZ, 0.08f, wingY - deckY + 0.04f, 0.26f, 0.08f, 0.09f, 0.11f)
        body.box(0f, wingY + 0.04f, wingZ + 0.04f, wingW, 0.06f, 0.34f, 1f, 1f, 1f)
        // Wing endplates
        trim.box(-wingW * 0.5f, wingY + 0.02f, wingZ + 0.04f, 0.05f, 0.22f, 0.42f, 0.09f, 0.10f, 0.12f)
        trim.box(wingW * 0.5f, wingY + 0.02f, wingZ + 0.04f, 0.05f, 0.22f, 0.42f, 0.09f, 0.10f, 0.12f)

        // Carbon front splitter, side skirts, and rear diffuser
        trim.box(0f, 0.23f, -hz - 0.04f, width + 0.06f, 0.07f, 0.32f, 0.08f, 0.09f, 0.11f)
        trim.box(-width * 0.5f - 0.02f, 0.25f, 0f, 0.10f, 0.08f, length - 0.9f, 0.08f, 0.09f, 0.11f)
        trim.box(width * 0.5f + 0.02f, 0.25f, 0f, 0.10f, 0.08f, length - 0.9f, 0.08f, 0.09f, 0.11f)
        trim.box(0f, 0.30f, hz + 0.01f, width - 0.18f, 0.22f, 0.18f, 0.06f, 0.07f, 0.09f)

        // Dual metallic exhaust pipes
        trim.box(-0.42f, 0.28f, hz + 0.10f, 0.16f, 0.12f, 0.18f, 0.72f, 0.76f, 0.80f)
        trim.box(0.42f, 0.28f, hz + 0.10f, 0.16f, 0.12f, 0.18f, 0.72f, 0.76f, 0.80f)

        // Side mirrors
        body.box(-width * 0.5f - 0.10f, deckY + 0.10f, -0.58f, 0.22f, 0.10f, 0.18f, 1f, 1f, 1f)
        body.box(width * 0.5f + 0.10f, deckY + 0.10f, -0.58f, 0.22f, 0.10f, 0.18f, 1f, 1f, 1f)

        // Bright white LED headlights (front = -Z)
        trim.box(-width * 0.34f, 0.58f, -hz - 0.01f, 0.42f, 0.12f, 0.08f, 0.95f, 0.98f, 1.0f)
        trim.box(width * 0.34f, 0.58f, -hz - 0.01f, 0.42f, 0.12f, 0.08f, 0.95f, 0.98f, 1.0f)

        // Deep rear taillight bar housing
        trim.box(0f, 0.62f, hz + 0.015f, width - 0.28f, 0.11f, 0.06f, 0.22f, 0.02f, 0.04f)

        return PlayerCarMeshes(body.build(), trim.build(), stripe.build())
    }

    fun buildWheel(): LitMesh {
        val b = LitMeshBuilder()
        // Dark rubber tire
        b.cylinderX(0f, 0f, 0f, radius = 0.36f, width = 0.30f, segments = 14, r = 0.09f, g = 0.10f, b = 0.12f)
        // Bright alloy rim hubcap on both sides
        b.cylinderX(0f, 0f, 0f, radius = 0.21f, width = 0.33f, segments = 10, r = 0.80f, g = 0.84f, b = 0.88f)
        // Inner spoke cross accent so spin is clearly visible!
        b.box(0f, 0f, 0f, 0.35f, 0.38f, 0.07f, 0.22f, 0.25f, 0.30f)
        b.box(0f, 0f, 0f, 0.35f, 0.07f, 0.38f, 0.22f, 0.25f, 0.30f)
        return b.build()
    }

    /**
     * Traffic car mesh: type 0 = sedan, 1 = SUV, 2 = coupe, 3 = van.
     * Uses white body color tinted per instance via uTintColor.
     */
    class TrafficMesh(val body: LitMesh, val trim: LitMesh)

    fun buildTrafficCar(type: Int): TrafficMesh {
        val body = LitMeshBuilder()
        val trim = LitMeshBuilder()
        when (type) {
            1 -> { // SUV
                body.box(0f, 0.62f, 0f, 2.02f, 0.68f, 4.40f, 1f, 1f, 1f)
                body.taperedBox(0.94f, 1.56f, 2.05f, -0.95f, 1.88f, 1.88f, -0.60f, 1.66f, 1f, 1f, 1f)
                trim.taperedBox(0.96f, 1.48f, 2.00f, -0.92f, 1.90f, 1.86f, -0.62f, 1.68f, 0.09f, 0.14f, 0.20f)
                addTrafficWheelsAndLights(trim, 2.02f, 4.40f, 0.66f)
            }
            2 -> { // Sport coupe
                body.box(0f, 0.50f, 0f, 1.96f, 0.48f, 4.20f, 1f, 1f, 1f)
                body.taperedBox(0.72f, 1.18f, 1.25f, -0.82f, 1.72f, 0.72f, -0.24f, 1.40f, 1f, 1f, 1f)
                trim.taperedBox(0.74f, 1.12f, 1.20f, -0.78f, 1.74f, 0.70f, -0.28f, 1.42f, 0.08f, 0.12f, 0.18f)
                addTrafficWheelsAndLights(trim, 1.96f, 4.20f, 0.58f)
            }
            3 -> { // Box delivery van
                body.box(0f, 0.98f, 0.22f, 2.12f, 1.52f, 4.85f, 1f, 1f, 1f)
                trim.box(0f, 1.26f, -2.21f, 1.82f, 0.52f, 0.08f, 0.10f, 0.15f, 0.22f)
                addTrafficWheelsAndLights(trim, 2.12f, 4.85f, 0.64f)
            }
            else -> { // Sedan
                body.box(0f, 0.54f, 0f, 1.90f, 0.52f, 4.25f, 1f, 1f, 1f)
                body.taperedBox(0.78f, 1.32f, 1.45f, -0.95f, 1.72f, 0.95f, -0.35f, 1.44f, 1f, 1f, 1f)
                trim.taperedBox(0.80f, 1.26f, 1.42f, -0.90f, 1.74f, 0.92f, -0.38f, 1.46f, 0.09f, 0.14f, 0.20f)
                addTrafficWheelsAndLights(trim, 1.90f, 4.25f, 0.60f)
            }
        }
        return TrafficMesh(body.build(), trim.build())
    }

    private fun addTrafficWheelsAndLights(trim: LitMeshBuilder, w: Float, len: Float, lightY: Float) {
        val wx = w * 0.48f
        val wz = len * 0.31f
        trim.cylinderX(-wx, 0.33f, -wz, 0.33f, 0.26f, 10, 0.10f, 0.10f, 0.12f)
        trim.cylinderX(wx, 0.33f, -wz, 0.33f, 0.26f, 10, 0.10f, 0.10f, 0.12f)
        trim.cylinderX(-wx, 0.33f, wz, 0.33f, 0.26f, 10, 0.10f, 0.10f, 0.12f)
        trim.cylinderX(wx, 0.33f, wz, 0.33f, 0.26f, 10, 0.10f, 0.10f, 0.12f)
        val hz = len * 0.5f + 0.02f
        // Glowing crimson taillights facing player (+Z)
        trim.box(-w * 0.32f, lightY, hz, 0.42f, 0.16f, 0.06f, 1.0f, 0.12f, 0.16f)
        trim.box(w * 0.32f, lightY, hz, 0.42f, 0.16f, 0.06f, 1.0f, 0.12f, 0.16f)
        // Warm headlights (-Z)
        trim.box(-w * 0.32f, lightY, -hz, 0.38f, 0.14f, 0.06f, 1.0f, 0.96f, 0.80f)
        trim.box(w * 0.32f, lightY, -hz, 0.38f, 0.14f, 0.06f, 1.0f, 0.96f, 0.80f)
    }

    fun buildPalmTree(): LitMesh {
        val b = LitMeshBuilder()
        // Curved segmented trunk
        b.cylinderY(0.0f, 0f, 2.2f, 0f, 0.34f, 0.26f, 7, 0.46f, 0.31f, 0.18f)
        b.cylinderY(0.18f, 2.1f, 4.4f, 0f, 0.26f, 0.20f, 7, 0.52f, 0.35f, 0.20f)
        b.cylinderY(0.45f, 4.3f, 6.4f, 0f, 0.20f, 0.16f, 7, 0.56f, 0.39f, 0.22f)
        // Lush palm frond crown
        val cx = 0.48f
        val cy = 6.3f
        val fronds = 7
        for (i in 0 until fronds) {
            val ang = (i.toFloat() / fronds) * Math.PI.toFloat() * 2f
            val dx = cos(ang)
            val dz = sin(ang)
            val px = -dz * 0.48f
            val pz = dx * 0.48f
            val midX = cx + dx * 1.9f
            val midZ = dz * 1.9f
            val tipX = cx + dx * 3.5f
            val tipZ = dz * 3.5f
            val shade = if (i % 2 == 0) 0.10f else 0.0f
            b.quad(
                cx - px * 0.35f, cy, -pz * 0.35f,
                cx + px * 0.35f, cy, pz * 0.35f,
                midX + px, cy + 0.55f, midZ + pz,
                midX - px, cy + 0.55f, midZ - pz,
                0.16f + shade, 0.62f + shade, 0.22f
            )
            b.tri(
                midX - px, cy + 0.55f, midZ - pz,
                midX + px, cy + 0.55f, midZ + pz,
                tipX, cy - 0.55f, tipZ,
                0.22f + shade, 0.72f + shade, 0.26f
            )
        }
        return b.build()
    }

    fun buildPineTree(): LitMesh {
        val b = LitMeshBuilder()
        b.cylinderY(0f, 0f, 2.0f, 0f, 0.32f, 0.24f, 6, 0.38f, 0.24f, 0.14f)
        b.cylinderY(0f, 1.6f, 4.2f, 0f, 2.3f, 0.1f, 7, 0.10f, 0.38f, 0.20f)
        b.cylinderY(0f, 3.2f, 5.8f, 0f, 1.8f, 0.1f, 7, 0.14f, 0.48f, 0.26f)
        b.cylinderY(0f, 4.8f, 7.2f, 0f, 1.2f, 0.02f, 7, 0.88f, 0.94f, 0.98f) // snow cap!
        return b.build()
    }

    fun buildSkyscraper(): LitMesh {
        val b = LitMeshBuilder()
        // Tall dark indigo glass tower
        b.box(0f, 12f, 0f, 7.2f, 24f, 7.2f, 0.10f, 0.12f, 0.24f)
        // Lit cyan & magenta neon window bands
        for (row in 0 until 7) {
            val y = 3.2f + row * 2.9f
            val isCyan = row % 2 == 0
            val r = if (isCyan) 0.10f else 0.98f
            val g = if (isCyan) 0.90f else 0.22f
            val bl = if (isCyan) 1.0f else 0.76f
            b.box(0f, y, 0f, 7.36f, 0.42f, 7.36f, r, g, bl)
        }
        // Rooftop spire beacon
        b.box(0f, 24.4f, 0f, 5.2f, 0.8f, 5.2f, 0.18f, 0.20f, 0.36f)
        b.box(0f, 26.2f, 0f, 0.5f, 3.0f, 0.5f, 0.0f, 0.95f, 1.0f)
        return b.build()
    }

    fun buildMountainPeak(snowy: Boolean): LitMesh {
        val b = LitMeshBuilder()
        if (snowy) {
            b.cylinderY(0f, 0f, 18f, 0f, 16f, 5.5f, 6, 0.34f, 0.40f, 0.48f)
            b.cylinderY(0f, 16f, 26f, 0f, 6.2f, 0.2f, 6, 0.94f, 0.97f, 1.0f)
        } else {
            b.cylinderY(0f, 0f, 16f, 0f, 14f, 2.5f, 6, 0.78f, 0.52f, 0.34f)
        }
        return b.build()
    }

    fun buildGantryArch(): LitMesh {
        val b = LitMeshBuilder()
        val span = 7.4f
        // Left & right steel pillars
        b.box(-span, 3.6f, 0f, 0.65f, 7.2f, 0.65f, 0.25f, 0.28f, 0.34f)
        b.box(span, 3.6f, 0f, 0.65f, 7.2f, 0.65f, 0.25f, 0.28f, 0.34f)
        // Overhead truss banner beam
        b.box(0f, 7.1f, 0f, span * 2f + 0.8f, 1.15f, 0.95f, 0.14f, 0.16f, 0.22f)
        // Glowing accent light strip (tinted by biome)
        b.box(0f, 6.6f, 0.50f, span * 1.9f, 0.28f, 0.12f, 1f, 0.85f, 0.25f)
        b.box(0f, 7.55f, 0.50f, span * 1.9f, 0.22f, 0.12f, 0.10f, 0.95f, 1.0f)
        return b.build()
    }

    fun buildStreetLamp(): LitMesh {
        val b = LitMeshBuilder()
        b.box(0f, 2.8f, 0f, 0.20f, 5.6f, 0.20f, 0.28f, 0.30f, 0.36f)
        b.box(0.85f, 5.55f, 0f, 1.8f, 0.16f, 0.18f, 0.28f, 0.30f, 0.36f)
        b.box(1.55f, 5.42f, 0f, 0.52f, 0.14f, 0.30f, 1.0f, 0.95f, 0.72f)
        return b.build()
    }

    fun buildCoin(): LitMesh {
        val b = LitMeshBuilder()
        b.cylinderX(0f, 0f, 0f, radius = 0.52f, width = 0.16f, segments = 12, r = 1.0f, g = 0.80f, b = 0.10f)
        b.cylinderX(0f, 0f, 0f, radius = 0.34f, width = 0.20f, segments = 10, r = 1.0f, g = 0.95f, b = 0.45f)
        return b.build()
    }

    fun buildNitroCanister(): LitMesh {
        val b = LitMeshBuilder()
        b.cylinderY(0f, -0.55f, 0.55f, 0f, 0.36f, 0.36f, 10, 0.02f, 0.88f, 1.0f)
        b.cylinderY(0f, 0.55f, 0.72f, 0f, 0.30f, 0.16f, 8, 0.92f, 0.96f, 1.0f)
        b.cylinderY(0f, -0.68f, -0.55f, 0f, 0.26f, 0.34f, 8, 0.10f, 0.20f, 0.32f)
        return b.build()
    }

    fun buildFlameCone(): LitMesh {
        val b = LitMeshBuilder()
        b.cylinderY(0f, 0f, 1.2f, 0f, 0.16f, 0.02f, 8, 0.10f, 0.92f, 1.0f)
        return b.build()
    }

    fun buildUnitCube(): LitMesh {
        val b = LitMeshBuilder()
        b.box(0f, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f)
        return b.build()
    }

    fun buildContactShadow(): UnlitMesh {
        val segs = 12
        val floats = segs * 3 * UnlitMesh.STRIDE_FLOATS
        val arr = FloatArray(floats)
        var i = 0
        for (s in 0 until segs) {
            val a0 = (s.toFloat() / segs) * Math.PI.toFloat() * 2f
            val a1 = ((s + 1).toFloat() / segs) * Math.PI.toFloat() * 2f
            // center vertex (dark)
            arr[i++] = 0f; arr[i++] = 0f; arr[i++] = 0f
            arr[i++] = 0f; arr[i++] = 0f; arr[i++] = 0f; arr[i++] = 0.62f
            // outer edge (transparent)
            arr[i++] = cos(a0) * 1.25f; arr[i++] = 0f; arr[i++] = sin(a0) * 2.45f
            arr[i++] = 0f; arr[i++] = 0f; arr[i++] = 0f; arr[i++] = 0f

            arr[i++] = cos(a1) * 1.25f; arr[i++] = 0f; arr[i++] = sin(a1) * 2.45f
            arr[i++] = 0f; arr[i++] = 0f; arr[i++] = 0f; arr[i++] = 0f
        }
        val buf = ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(arr).position(0)
        return UnlitMesh(buf, segs * 3)
    }

    fun buildGlowDisc(r: Float, g: Float, b: Float, alpha: Float): UnlitMesh {
        val segs = 20
        val arr = FloatArray(segs * 3 * UnlitMesh.STRIDE_FLOATS)
        var i = 0
        for (s in 0 until segs) {
            val a0 = (s.toFloat() / segs) * Math.PI.toFloat() * 2f
            val a1 = ((s + 1).toFloat() / segs) * Math.PI.toFloat() * 2f
            arr[i++] = 0f; arr[i++] = 0f; arr[i++] = 0f
            arr[i++] = r; arr[i++] = g; arr[i++] = b; arr[i++] = alpha

            arr[i++] = cos(a0); arr[i++] = sin(a0); arr[i++] = 0f
            arr[i++] = r; arr[i++] = g; arr[i++] = b; arr[i++] = 0f

            arr[i++] = cos(a1); arr[i++] = sin(a1); arr[i++] = 0f
            arr[i++] = r; arr[i++] = g; arr[i++] = b; arr[i++] = 0f
        }
        val buf = ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(arr).position(0)
        return UnlitMesh(buf, segs * 3)
    }
}
