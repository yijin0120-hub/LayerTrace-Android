// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.*
import java.nio.*
import java.util.zip.ZipFile
import java.util.zip.ZipEntry
import java.util.zip.CheckedInputStream
import java.util.zip.CRC32
import javax.xml.parsers.SAXParserFactory
import kotlin.math.*

internal const val MINT = 0x65dca6

class Mesh(val glb: ByteBuffer, val bounds: Extent, val instances: List<MeshInstance>, val faces: Int,
           val hiddenHelpers: Boolean = false, val hasNegativeParts: Boolean = false,
           val plate: PreviewPlate? = null) : Preview {
    val parts get() = instances.size
}

data class MeshInstance(val objectId: String, val name: String, val color: Int?, val bounds: Extent,
                        val firstFace: Int, val faces: Int)

// Use glTF Y-up coordinates and expand triangles to retain hard edges.
internal class Geometry(expectedFaces: Int = 1024) {
    val bounds = Extent()
    private val instances = mutableListOf<MeshInstance>()
    private var local = Extent()
    private var firstFace = 0
    // Store positions once per triangle until the final GLB size is known.
    // Fixed blocks avoid copying a growing interleaved buffer on large imports.
    private val blocks = ArrayList<ByteBuffer>()
    private fun block(faces: Int) = ByteBuffer.allocate(40*faces).order(ByteOrder.LITTLE_ENDIAN).also { blocks.add(it) }
    private var buffer = block(expectedFaces.coerceIn(1,8192))
    private var submitted = 0
    private var accepted = 0
    private val tri = FloatArray(9)
    private var offset = 0
    fun vertex(x: Float, y: Float, z: Float, color: Int) {
        local.add(x,y,z)
        tri[offset++] = x; tri[offset++] = z; tri[offset++] = -y
        if (offset != 9) return
        offset = 0
        validate(++submitted <= MAX_FACES, R.string.err_faces)
        if (normalLength() <= 1e-12f) return
        if (!buffer.hasRemaining()) buffer=block(8192)
        for (value in tri) buffer.putFloat(value)
        buffer.putInt(color)
        accepted++
    }

    private val normal=FloatArray(3)
    private fun normalLength(): Float {
        val a = tri[3]-tri[0]; val b = tri[4]-tri[1]; val c = tri[5]-tri[2]
        val d = tri[6]-tri[0]; val e = tri[7]-tri[1]; val f = tri[8]-tri[2]
        val u = b*f-c*e; val v = c*d-a*f; val w = a*e-b*d
        normal[0]=u; normal[1]=v; normal[2]=w
        return sqrt(u*u+v*v+w*w)
    }

    fun endInstance(id: String, name: String, color: Int?) {
        val end = accepted
        if (end > firstFace) {
            instances.add(MeshInstance(id,name,color,local,firstFace,end-firstFace))
            bounds.add(local.low[0],local.low[1],local.low[2])
            bounds.add(local.high[0],local.high[1],local.high[2])
        }
        firstFace = end
        local = Extent()
    }

    fun finish(plate:PreviewPlate?=null, hiddenHelpers:Boolean=false, hasNegativeParts:Boolean=false): Mesh {
        validate(accepted > 0 && offset == 0, R.string.err_mesh)
        val n = accepted * 3
        val grid=plate?.let { ReferenceGrid(bounds,it) }
        val count=n+(grid?.vertices ?: 0)
        val glb=meshBuffer(grid?.scene ?: bounds,count,count)
        for (chunk in blocks) {
            chunk.flip()
            while (chunk.hasRemaining()) {
                for (i in tri.indices) tri[i]=chunk.float
                val color=chunk.int
                val len=normalLength()
                for (i in 0..6 step 3) {
                    glb.putFloat(tri[i]).putFloat(tri[i+1]).putFloat(tri[i+2])
                    glb.putFloat(normal[0]/len).putFloat(normal[1]/len).putFloat(normal[2]/len)
                    glb.put((color shr 16).toByte()).put((color shr 8).toByte()).put(color.toByte()).put(255.toByte())
                }
            }
        }
        blocks.clear()
        // Keep model vertices first and their indices last. Picking and thumbnails
        // read just the original faces, never the reference plane.
        grid?.writeTo(glb)
        for(i in n until count) glb.putInt(i)
        repeat(n) { glb.putInt(it) }
        glb.flip()
        return Mesh(glb,bounds,instances,n/3,hiddenHelpers,hasNegativeParts,plate)
    }
}

private class ReferenceGrid(bounds:Extent,plate:PreviewPlate) {
    private val rx=plate.width*.5f
    private val ry=plate.depth*.5f
    private val step=plate.spacing
    private val nx=ceil(rx/step).toInt()-1
    private val ny=ceil(ry/step).toInt()-1
    val vertices=(2*nx+2*ny+6)*6
    private val span=max(bounds.span(0),bounds.span(1)).coerceAtLeast(bounds.span(2)*.6f)
    private val halfWidth=minOf(span*.0012f,step*.025f,min(rx,ry)*.05f)
    private val x=bounds.center(0).toFloat()
    private val y=bounds.center(1).toFloat()
    private val z=bounds.low[2]-span*.004f
    val scene=Extent().apply {
        low[0]=min(x-rx,bounds.low[0])
        low[1]=min(y-ry,bounds.low[1])
        low[2]=z
        high[0]=max(x+rx,bounds.high[0])
        high[1]=max(y+ry,bounds.high[1])
        high[2]=bounds.high[2]
    }

    fun writeTo(buffer:ByteBuffer) {
        fun vertex(dx:Float,dy:Float) {
            buffer.putFloat(x+dx).putFloat(z).putFloat(-y-dy)
            buffer.putFloat(0f).putFloat(1f).putFloat(0f)
            buffer.putInt(0xff496a25.toInt()) // RGBA, little endian
        }
        fun strip(l:Float,b:Float,r:Float,t:Float) {
            vertex(l,b); vertex(r,b); vertex(r,t)
            vertex(l,b); vertex(r,t); vertex(l,t)
        }
        fun vertical(d:Float)=strip(max(-rx,d-halfWidth),-ry,min(rx,d+halfWidth),ry)
        fun horizontal(d:Float)=strip(-rx,max(-ry,d-halfWidth),rx,min(ry,d+halfWidth))
        for(i in -nx..nx) vertical(i*step)
        for(i in -ny..ny) horizontal(i*step)
        vertical(-rx); vertical(rx); horizontal(-ry); horizontal(ry)
    }
}

// All local meshes use 28-byte vertex records followed by unsigned 32-bit indices.
internal fun meshBuffer(bounds: Extent, n: Int, indices: Int): ByteBuffer {
    val size=n*28
    val lo = bounds.low; val hi = bounds.high
    val json = """{"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],
      "nodes":[{"mesh":0,"rotation":[0.38268343,0,0,0.92387953]}],
      "meshes":[{"primitives":[{"attributes":{"POSITION":0,"NORMAL":1,"COLOR_0":2},"material":0,"indices":3}]}],
      "materials":[{"doubleSided":true,"pbrMetallicRoughness":{"metallicFactor":0,"roughnessFactor":0.75}}],
      "buffers":[{"byteLength":${size+indices*4}}],
      "bufferViews":[{"buffer":0,"byteLength":$size,"byteStride":28,"target":34962},
                     {"buffer":0,"byteOffset":$size,"byteLength":${indices*4},"target":34963}],
      "accessors":[{"bufferView":0,"componentType":5126,"count":$n,"type":"VEC3",
      "min":[${lo[0]},${lo[2]},${-hi[1]}],"max":[${hi[0]},${hi[2]},${-lo[1]}]},
      {"bufferView":0,"byteOffset":12,"componentType":5126,"count":$n,"type":"VEC3"},
      {"bufferView":0,"byteOffset":24,"componentType":5121,"normalized":true,"count":$n,"type":"VEC4"},
      {"bufferView":1,"componentType":5125,"count":$indices,"type":"SCALAR"}]}"""
    val text = json.padEnd((json.length+3) and -4).toByteArray()
    val glb = ByteBuffer.allocateDirect(28+text.size+size+indices*4).order(ByteOrder.LITTLE_ENDIAN)
    glb.putInt(0x46546c67).putInt(2).putInt(glb.capacity())
    glb.putInt(text.size).putInt(0x4e4f534a).put(text)
    glb.putInt(size+indices*4).putInt(0x004e4942)
    return glb
}

fun readStl(file: File): Mesh {
    val geo = Geometry()
    val head = ByteArray(84)
    val count = file.inputStream().use {
        if (it.read(head) == 84) ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN).getInt(80) else -1
    }
    if (count >= 0 && 84L+50L*count == file.length()) {
        validate(count <= MAX_FACES, R.string.err_faces)
        DataInputStream(file.inputStream().buffered()).use { input ->
            input.readFully(head)
            val face = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
            repeat(count) {
                input.readFully(head,0,50)
                face.position(12)
                repeat(3) { geo.vertex(face.float,face.float,face.float,MINT) }
            }
        }
    } else {
        val spaces = Regex("\\s+")
        file.forEachLine { line ->
            if (line.trimStart().startsWith("vertex",true)) {
                val f = line.trim().split(spaces)
                require(f.size == 4)
                geo.vertex(f[1].toFloat(),f[2].toFloat(),f[3].toFloat(),MINT)
            }
        }
    }
    geo.endInstance("","",null)
    return geo.finish(plate=PreviewPlate())
}

private data class Instance(val key: String, val matrix: FloatArray)

// Bambu Studio stores the role of each component occurrence separately from
// the mesh. A connector and its negative imprint may share the same object ID.
private class ComponentRole(val id:String, val subtype:String?) {
    val negative=subtype=="negative_part"
    val helper=negative || subtype=="modifier_part"
    var name=""
}

private fun componentRoles(xml:ByteArray):Map<String,List<ComponentRole>> {
    val objects=mutableMapOf<String,MutableList<ComponentRole>>()
    val path=mutableListOf<String>()
    var parts:MutableList<ComponentRole>?=null
    var count=0
    parseXml(xml,onEnd={ path.removeAt(path.lastIndex) }) { tag,a ->
        path.add(tag)
        require(path.size<=64)
        if(path.first()!="config" || path.getOrNull(1)!="object") return@parseXml
        when {
            path.size==2 -> {
                val id=requireNotNull(a.getValue("id"))
                parts=mutableListOf<ComponentRole>().also { require(objects.put(id,it)==null) }
            }
            path.size==3 && tag=="part" -> {
                require(++count<=30000)
                requireNotNull(parts).add(ComponentRole(requireNotNull(a.getValue("id")),a.getValue("subtype")))
            }
            path.size==4 && path[2]=="part" && tag=="metadata" && a.getValue("key")=="name" ->
                requireNotNull(parts).last().name=a.getValue("value").orEmpty().trim().take(256)
        }
    }
    return objects
}

private class Part(val id: String, val name: String, val color: Int?) {
    val children = mutableListOf<Instance>()
    var vertices = FloatArray(24)
    var indices = IntArray(24)
    var coords = 0
    var corners = 0
    fun vertex(x: Float, y: Float, z: Float) {
        if (coords==vertices.size) vertices=vertices.copyOf(coords*2)
        vertices[coords++]=x; vertices[coords++]=y; vertices[coords++]=z
    }
    fun face(a: Int, b: Int, c: Int) {
        if (corners==indices.size) indices=indices.copyOf(corners*2)
        indices[corners++]=a; indices[corners++]=b; indices[corners++]=c
    }
}

internal fun parseXml(xml: ByteArray, onEnd: ((String)->Unit)?=null, onTag: (String, Attributes) -> Unit) =
    parseXml(xml.inputStream(),onEnd,onTag)

// Reject DTDs before SAX sees them, even when the declaration spans reads.
private class XmlReader(input: InputStream): Reader() {
    private val source=input.reader(Charsets.UTF_8)
    private var tail=""
    override fun read(buffer: CharArray, start: Int, length: Int): Int {
        val n=source.read(buffer,start,length)
        if(n>0) {
            val text=tail+String(buffer,start,n)
            validate(!text.contains("<!DOCTYPE",true) && !text.contains("<!ENTITY",true),R.string.err_external)
            tail=text.takeLast(8)
        }
        return n
    }
    override fun close() = source.close()
}

private fun parseXml(input: InputStream, onEnd: ((String)->Unit)?=null, onTag: (String, Attributes) -> Unit) {
    val reader = SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().xmlReader
    reader.setEntityResolver { _,_ -> fail(R.string.err_external) }
    reader.contentHandler = object: DefaultHandler() {
        override fun startElement(uri: String, local: String, name: String, a: Attributes) = onTag(local,a)
        override fun endElement(uri: String, local: String, name: String) { onEnd?.invoke(local) }
    }
    reader.parse(org.xml.sax.InputSource(XmlReader(input)))
}

// Model XML may occupy the whole 100 MiB budget. Check actual bytes and CRC
// while parsing instead of keeping the extracted file and a UTF-16 copy.
private fun ZipFile.parseModel(entry: ZipEntry, onTag: (String, Attributes) -> Unit) {
    val crc=CRC32()
    var bytes=0L
    getInputStream(entry).use { raw ->
        val bounded=object: InputStream() {
            private val one=ByteArray(1)
            override fun read() = if(read(one,0,1)<0) -1 else one[0].toInt() and 255
            override fun read(b:ByteArray,off:Int,len:Int):Int {
                val n=raw.read(b,off,len)
                if(n>0) {
                    bytes+=n
                    validate(bytes<=entry.size,R.string.err_size)
                }
                return n
            }
        }
        parseXml(CheckedInputStream(bounded,crc),onTag=onTag)
    }
    validate(bytes==entry.size && crc.value==entry.crc,R.string.err_corrupt)
}

fun readAssembly(zip: ZipFile, plate:PreviewPlate=zip.readSettings(null).resolve(emptyMap()).previewPlate): Mesh {
    val parts = mutableMapOf<String,Part>()
    val roots = mutableListOf<Instance>()
    var root = "3D/3dmodel.model"
    if (zip.getEntry("_rels/.rels") != null) {
        parseXml(zip.checked("_rels/.rels", 262144)) { tag,a ->
            if (tag=="Relationship" && a.getValue("Type")?.endsWith("/3dmodel")==true)
                root = a.getValue("Target").trimStart('/')
        }
    }
    var objects = 0; var faces = 0; var points = 0; var references = 0
    val models = zip.entries().asSequence().filter { it.name.endsWith(".model",true) }.toList()
    validate(models.size in 1..MAX_MODELS, R.string.err_models)
    validate(models.all { it.size in 1..MAX_MODEL_XML.toLong() } &&
        models.sumOf { it.size } <= MAX_MODEL_XML,R.string.err_model_xml)
    val space = Regex("\\s+")
    for (entry in models) {
        val palettes = mutableMapOf<String,MutableList<Int>>()
        var palette: MutableList<Int>? = null
        var part: Part? = null
        var scale = 1f
        zip.parseModel(entry) { tag,a ->
            fun attr(k:String) = a.getValue(k) ?: fail(R.string.err_attribute)
            when (tag) {
                "model" -> scale = when (a.getValue("unit") ?: "millimeter") {
                    "micron" -> 0.001f; "centimeter" -> 10f; "meter" -> 1000f; "inch" -> 25.4f
                    "foot" -> 304.8f; "millimeter" -> 1f; else -> fail(R.string.err_unit)
                }
                "basematerials","colorgroup" -> {
                    palette = mutableListOf<Int>().also { palettes[attr("id")] = it }
                }
                "base","color" -> (a.getValue("displaycolor") ?: a.getValue("color"))?.let {
                    palette?.add(it.removePrefix("#").take(6).toInt(16))
                }
                "object" -> {
                    require(++objects <= 10000)
                    val color = palettes[a.getValue("pid")]?.getOrNull(a.getValue("pindex")?.toIntOrNull() ?: 0)
                    val id = attr("id")
                    val name = a.getValue("name").orEmpty().trim().take(256)
                    part = Part(id,name,color).also { require(parts.put(entry.name+"#"+id,it) == null) }
                }
                "vertex" -> {
                    require(++points <= MAX_FACES*3)
                    requireNotNull(part).vertex(attr("x").toFloat()*scale,attr("y").toFloat()*scale,attr("z").toFloat()*scale)
                }
                "triangle" -> {
                    validate(++faces <= MAX_FACES, R.string.err_faces)
                    requireNotNull(part).face(attr("v1").toInt(),attr("v2").toInt(),attr("v3").toInt())
                }
                "item","component" -> {
                    require(++references <= 30000)
                    val path = a.getValue("http://schemas.microsoft.com/3dmanufacturing/production/2015/06","path")
                    val target = when {
                        path == null -> entry.name
                        path.startsWith("/") -> path.drop(1)
                        else -> java.net.URI("/"+entry.name).resolve(path).path.trimStart('/')
                    }
                    val m = (a.getValue("transform") ?: "1 0 0 0 1 0 0 0 1 0 0 0").trim().split(space)
                        .map { it.toFloat() }.toFloatArray()
                    require(m.size==12 && m.all { it.isFinite() })
                    for (i in 9..11) m[i] *= scale
                    val ref = Instance(target+"#"+attr("objectid"),m)
                    if (tag=="component") requireNotNull(part).children.add(ref)
                    else if (entry.name==root) roots.add(ref)
                }
            }
        }
    }
    val roles=zip.optionalConfig("model_settings",::componentRoles)
    val geo = Geometry()
    val stack = mutableSetOf<String>()
    var hiddenHelpers=false
    var hasNegativeParts=false
    var visits = 0
    fun expand(ref: Instance, parent: FloatArray?, label:String="") {
        validate(++visits <= 30000 && stack.size < 32 && stack.add(ref.key), R.string.err_assembly)
        val p = parts[ref.key] ?: fail(R.string.err_missing)
        val t = ref.matrix
        val m = if (parent==null) t else FloatArray(12) { i ->
            val j=i%3; val k=i-j
            t[k]*parent[j]+t[k+1]*parent[3+j]+t[k+2]*parent[6+j]+(if (i>=9) parent[i] else 0f)
        }
        for (corner in 0 until p.corners) {
            val index=p.indices[corner]
            require(index in 0 until p.coords/3)
            val x = p.vertices[index*3]; val y = p.vertices[index*3+1]; val z = p.vertices[index*3+2]
            fun axis(j: Int) = x*m[j]+y*m[3+j]+z*m[6+j]+m[9+j]
            geo.vertex(axis(0),axis(1),axis(2),p.color ?: MINT)
        }
        if (p.corners>0) geo.endInstance(p.id,p.name.ifBlank { label },p.color)
        // Only trust a complete match at the build item's level. IDs are
        // local to their model file and may recur in nested assemblies.
        val hints=if(parent==null) roles[p.id]?.takeIf { list ->
            list.size==p.children.size && list.indices.all { i ->
                list[i].id==p.children[i].key.substringAfterLast('#')
            }
        } else null
        for ((index,child) in p.children.withIndex()) {
            val role=hints?.get(index)
            if(role?.helper==true) {
                hiddenHelpers=true
                if(role.negative) hasNegativeParts=true
            } else expand(child,m,role?.name.orEmpty())
        }
        stack.remove(ref.key)
    }
    for (r in roots) expand(r,null)
    parts.clear()
    return geo.finish(plate=plate,hiddenHelpers=hiddenHelpers,hasNegativeParts=hasNegativeParts)
}
