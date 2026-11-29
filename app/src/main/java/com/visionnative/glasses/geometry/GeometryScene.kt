package com.visionnative.glasses.geometry

import kotlin.math.*

data class GeometryScene(val width: Double, val height: Double, val projection: String, val approximate: Boolean,
    val description: String, val objects: List<GeometryObject>, val constraints: List<GeometryConstraint> = emptyList())
sealed interface GeometryObject { val id: String
    data class Point(override val id: String, val x: Double, val y: Double, val label: String? = null) : GeometryObject
    data class Edge(override val id: String, val kind: String, val from: String, val to: String) : GeometryObject
    data class Polygon(override val id: String, val vertices: List<String>) : GeometryObject
    data class Circle(override val id: String, val center: String, val radius: Double) : GeometryObject
    data class Arc(override val id: String, val center: String, val rx: Double, val ry: Double, val start: Double, val sweep: Double, val dashed: Boolean) : GeometryObject
    data class Angle(override val id: String, val vertex: String, val from: String, val to: String, val label: String?, val right: Boolean) : GeometryObject
    data class Label(override val id: String, val kind: String, val target: String, val text: String, val dx: Double = 0.0, val dy: Double = 0.0) : GeometryObject
    data class Mark(override val id: String, val kind: String, val target: String, val count: Int) : GeometryObject
    data class Axes(override val id: String, val origin: String, val xEnd: String, val yEnd: String) : GeometryObject
}
data class GeometryConstraint(val kind: String, val first: String, val second: String, val value: Double?, val source: String)
class InvalidScene : IllegalArgumentException("Invalid or inconsistent diagram")

object GeometryValidation {
    val edgeKinds = setOf("segment", "line", "ray", "dashed_line", "hidden_edge", "highlighted_edge")
    private fun ok(test: Boolean) { if (!test) throw InvalidScene() }
    fun validate(scene: GeometryScene): GeometryScene {
        ok(scene.width.isFinite() && scene.height.isFinite() && scene.width in 1.0..1000.0 && scene.height in 1.0..1000.0)
        ok(scene.projection in setOf("2d", "orthographic", "oblique") && scene.description.length <= 300)
        ok(scene.objects.size in 1..160 && scene.constraints.size <= 64)
        val ids = scene.objects.map { it.id }; ok(ids.distinct().size == ids.size && ids.all { it.matches(Regex("[A-Za-z][A-Za-z0-9_-]{0,31}")) })
        val points = scene.objects.filterIsInstance<GeometryObject.Point>().associateBy { it.id }
        val objects = scene.objects.associateBy { it.id }
        ok(points.size in 1..64)
        fun point(id: String) = points[id] ?: throw InvalidScene()
        fun edge(id: String) = objects[id] as? GeometryObject.Edge ?: throw InvalidScene()
        fun vector(e: GeometryObject.Edge): Pair<Double, Double> { val a=point(e.from); val b=point(e.to); return b.x-a.x to b.y-a.y }
        fun length(v: Pair<Double,Double>) = hypot(v.first,v.second)
        fun label(value: String?) { ok(value == null || value.length in 1..48 && value.none { it.code < 32 || it == '<' || it == '>' || it == '\\' }) }
        scene.objects.forEach { o -> when(o) {
            is GeometryObject.Point -> { ok(o.x.isFinite() && o.y.isFinite() && o.x in 0.0..scene.width && o.y in 0.0..scene.height); label(o.label) }
            is GeometryObject.Edge -> { ok(o.kind in edgeKinds); ok(length(vector(o)) > 1e-6) }
            is GeometryObject.Polygon -> { ok(o.vertices.size in 3..32 && o.vertices.distinct().size == o.vertices.size); o.vertices.forEach { point(it) }; val area=o.vertices.indices.sumOf { i -> val a=point(o.vertices[i]); val b=point(o.vertices[(i+1)%o.vertices.size]); a.x*b.y-b.x*a.y }; ok(abs(area)>1e-6) }
            is GeometryObject.Circle -> { val c=point(o.center); ok(o.radius.isFinite() && o.radius>0 && c.x-o.radius>=0 && c.x+o.radius<=scene.width && c.y-o.radius>=0 && c.y+o.radius<=scene.height) }
            is GeometryObject.Arc -> { val c=point(o.center); ok(listOf(o.rx,o.ry,o.start,o.sweep).all { it.isFinite() }); ok(o.rx>0 && o.ry>0 && abs(o.sweep) in 0.01..360.0 && abs(o.start)<=3600 && c.x-o.rx>=0 && c.x+o.rx<=scene.width && c.y-o.ry>=0 && c.y+o.ry<=scene.height) }
            is GeometryObject.Angle -> { val v=point(o.vertex); val a=point(o.from); val b=point(o.to); val u=a.x-v.x to a.y-v.y; val w=b.x-v.x to b.y-v.y; ok(length(u)>1e-6 && length(w)>1e-6); if(o.right) ok(abs(u.first*w.first+u.second*w.second)/(length(u)*length(w))<0.035); label(o.label) }
            is GeometryObject.Label -> { ok(o.kind in setOf("label","vertex_label","dimension_label")); ok(objects[o.target] is GeometryObject.Point || objects[o.target] is GeometryObject.Edge || objects[o.target] is GeometryObject.Circle); ok(o.dx.isFinite() && o.dy.isFinite() && abs(o.dx)<=100 && abs(o.dy)<=100); label(o.text) }
            is GeometryObject.Mark -> { edge(o.target); ok(o.kind in setOf("parallel_mark","equal_mark") && o.count in 1..3) }
            is GeometryObject.Axes -> { val a=point(o.origin); val x=point(o.xEnd); val y=point(o.yEnd); ok(hypot(x.x-a.x,x.y-a.y)>1e-6 && hypot(y.x-a.x,y.y-a.y)>1e-6) }
        } }
        if(scene.projection=="2d") {
            scene.objects.filterIsInstance<GeometryObject.Mark>().groupBy { it.kind to it.count }.values.forEach { marks ->
                if(marks.size>1){val base=vector(edge(marks.first().target));marks.drop(1).forEach { mark->val other=vector(edge(mark.target));ok(if(mark.kind=="equal_mark")abs(length(base)-length(other))/max(length(base),length(other))<0.035 else abs(base.first*other.second-base.second*other.first)/(length(base)*length(other))<0.035) }}
            }
        }
        scene.constraints.forEach { c ->
            ok(c.source in setOf("given","derived")); if(c.value!=null) ok(c.value.isFinite())
            when(c.kind) {
                "parallel", "perpendicular", "equal_length" -> { val a=vector(edge(c.first)); val b=vector(edge(c.second)); val la=length(a); val lb=length(b)
                    ok(when(c.kind) { "parallel" -> abs(a.first*b.second-a.second*b.first)/(la*lb)<0.035; "perpendicular" -> abs(a.first*b.first+a.second*b.second)/(la*lb)<0.035; else -> abs(la-lb)/max(la,lb)<0.035 }) }
                "point_on_circle" -> { val p=point(c.first); val circle=objects[c.second] as? GeometryObject.Circle ?: throw InvalidScene(); val center=point(circle.center); ok(abs(hypot(p.x-center.x,p.y-center.y)-circle.radius)/circle.radius<0.035) }
                "angle_degrees" -> { val a=objects[c.first] as? GeometryObject.Angle ?: throw InvalidScene(); val v=point(a.vertex); val p=point(a.from); val q=point(a.to); val ux=p.x-v.x; val uy=p.y-v.y; val wx=q.x-v.x; val wy=q.y-v.y; val angle=acos(((ux*wx+uy*wy)/(hypot(ux,uy)*hypot(wx,wy))).coerceIn(-1.0,1.0))*180/PI; ok(c.value!=null && c.value in 0.0..180.0 && abs(angle-c.value)<2.0) }
                else -> throw InvalidScene()
            }
        }
        return scene
    }
}

data class DiagramTransform(val scale: Double, val x: Double, val y: Double) {
    fun map(px: Double, py: Double) = x+px*scale to y+py*scale
    companion object { fun fit(scene: GeometryScene, width: Double, height: Double, padding: Double = 28.0): DiagramTransform {
        val s=min((width-2*padding).coerceAtLeast(1.0)/scene.width,(height-2*padding).coerceAtLeast(1.0)/scene.height)
        return DiagramTransform(s,(width-scene.width*s)/2,(height-scene.height*s)/2)
    } }
}
data class LabelBox(val x: Double,val y: Double,val width: Double,val height: Double) {
    fun overlap(b: LabelBox) = max(0.0,min(x+width,b.x+b.width)-max(x,b.x))*max(0.0,min(y+height,b.y+b.height)-max(y,b.y))
}
object DiagramLabels {
    fun place(x: Double,y: Double,w: Double,h: Double,vw: Double,vh: Double,existing: List<LabelBox>): LabelBox {
        val width=min(w,(vw-8).coerceAtLeast(1.0)); val height=min(h,(vh-8).coerceAtLeast(1.0))
        val offsets=listOf(8.0 to -h-8,-w-8 to -h-8,8.0 to 8.0,-w-8 to 8.0,0.0 to -2*h-12,0.0 to h+12)
        return offsets.map { (dx,dy)->LabelBox((x+dx).coerceIn(4.0,(vw-width-4).coerceAtLeast(4.0)),(y+dy).coerceIn(4.0,(vh-height-4).coerceAtLeast(4.0)),width,height) }
            .minByOrNull { box -> existing.sumOf { box.overlap(it) } }!!
    }
}
