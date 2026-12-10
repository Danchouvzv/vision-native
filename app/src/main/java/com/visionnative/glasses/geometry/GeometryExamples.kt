package com.visionnative.glasses.geometry

import kotlin.math.*

/** Explicit local educational fixtures/templates. Never used to guess a missing photographed figure. */
object GeometryExamples {
    fun triangle() = GeometryScene(100.0,100.0,"2d",false,"Local 6–8–10 right-triangle example",listOf(
        GeometryObject.Point("A",15.0,20.0,"A"),GeometryObject.Point("B",15.0,80.0,"B"),GeometryObject.Point("C",95.0,80.0,"C"),
        GeometryObject.Edge("AB","segment","A","B"),GeometryObject.Edge("BC","segment","B","C"),GeometryObject.Edge("AC","segment","A","C"),
        GeometryObject.Angle("rightB","B","A","C",null,true),GeometryObject.Label("lengthAB","dimension_label","AB","6 cm"),GeometryObject.Label("lengthBC","dimension_label","BC","8 cm")
    ),listOf(GeometryConstraint("perpendicular","AB","BC",null,"given")))
    private data class V(val x: Double,val y: Double,val z: Double) {
        operator fun minus(b: V)=V(x-b.x,y-b.y,z-b.z)
        operator fun plus(b: V)=V(x+b.x,y+b.y,z+b.z)
        operator fun times(s: Double)=V(x*s,y*s,z*s)
        fun dot(b: V)=x*b.x+y*b.y+z*b.z
        fun cross(b: V)=V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x)
        fun normalized(): V { val n=sqrt(dot(this));return this*(1/n) }
    }
    private fun solid(vertices: List<V>,faces: List<List<Int>>,name: String,labels: List<String>?=null): GeometryScene {
        val view=V(4.0,-6.0,5.0).normalized();val u=V(0.0,0.0,1.0).cross(view).normalized();val v=view.cross(u)
        val center=vertices.fold(V(0.0,0.0,0.0)) { a,b->a+b }*(1.0/vertices.size)
        val projected=vertices.map { it.dot(u) to -it.dot(v) };val minX=projected.minOf { it.first };val maxX=projected.maxOf { it.first };val minY=projected.minOf { it.second };val maxY=projected.maxOf { it.second }
        val scale=76.0/max(maxX-minX,maxY-minY)
        // Centre the narrower dimension too, so the schematic sits in the middle of the canvas.
        val offsetX=12+(76-(maxX-minX)*scale)/2;val offsetY=12+(76-(maxY-minY)*scale)/2
        val points=projected.mapIndexed { i,p->GeometryObject.Point("P$i",offsetX+(p.first-minX)*scale,offsetY+(p.second-minY)*scale,labels?.getOrNull(i) ?: ('A'.code+i).toChar().toString()) }
        val edges=linkedMapOf<Pair<Int,Int>,Boolean>()
        faces.forEach { face ->
            val a=vertices[face[0]];val b=vertices[face[1]];val c=vertices[face[2]]
            var normal=(b-a).cross(c-a);val faceCenter=face.map { vertices[it] }.fold(V(0.0,0.0,0.0)) { p,q->p+q }*(1.0/face.size)
            if(normal.dot(faceCenter-center)<0)normal=normal*(-1.0)
            val visible=normal.dot(view)>1e-9
            face.indices.forEach { i->val x=face[i];val y=face[(i+1)%face.size];val key=min(x,y) to max(x,y);edges[key]=(edges[key] ?: false)||visible }
        }
        val lines=edges.entries.mapIndexed { i,(edge,visible)->GeometryObject.Edge("E$i",if(visible)"segment" else "hidden_edge","P${edge.first}","P${edge.second}") }
        return GeometryValidation.validate(GeometryScene(100.0,100.0,"orthographic",true,"$name — projected schematic, not measurement evidence",points+lines))
    }
    fun prism(triangular: Boolean=false,cube: Boolean=false): GeometryScene {
        if(triangular) {
            // Base turned 30° so no two vertices project onto one vertical line (at 0° B and C nearly coincide on screen).
            val turn=PI/6;val base=listOf(-30.0 to -18.0,30.0 to -18.0,0.0 to 30.0).map { (x,y)->V(x*cos(turn)-y*sin(turn),x*sin(turn)+y*cos(turn),-25.0) };val all=base+base.map { V(it.x,it.y,25.0) }
            return solid(all,listOf(listOf(0,1,2),listOf(3,4,5),listOf(0,1,4,3),listOf(1,2,5,4),listOf(2,0,3,5)),"Triangular prism")
        }
        val y=if(cube)25.0 else 18.0
        val all=listOf(V(-25.0,-y,-25.0),V(25.0,-y,-25.0),V(25.0,y,-25.0),V(-25.0,y,-25.0),V(-25.0,-y,25.0),V(25.0,-y,25.0),V(25.0,y,25.0),V(-25.0,y,25.0))
        return solid(all,listOf(listOf(0,1,2,3),listOf(4,5,6,7),listOf(0,1,5,4),listOf(1,2,6,5),listOf(2,3,7,6),listOf(3,0,4,7)),if(cube)"Cube" else "Rectangular prism")
    }
    fun pyramid(sides: Int=4): GeometryScene {
        require(sides in 3..8)
        val base=(0 until sides).map { val a=2*PI*it/sides;V(32*cos(a),32*sin(a),0.0) }
        // Conventional naming: base A, B, C, … and apex S.
        val labels=(0 until sides).map { ('A'.code+it).toChar().toString() }+"S"
        return solid(base+V(0.0,0.0,50.0),listOf((0 until sides).toList())+(0 until sides).map { listOf(it,(it+1)%sides,sides) },"Pyramid",labels)
    }
    fun cylinder(topRadius: Double=28.0): GeometryScene {
        val objects=mutableListOf<GeometryObject>(GeometryObject.Point("O",50.0,23.0,"O"),GeometryObject.Point("O1",50.0,77.0,"O₁"),
            GeometryObject.Point("LT",50-topRadius,23.0),GeometryObject.Point("RT",50+topRadius,23.0),GeometryObject.Point("LB",22.0,77.0),GeometryObject.Point("RB",78.0,77.0),
            GeometryObject.Arc("top","O",topRadius,8.0,0.0,360.0,false),GeometryObject.Arc("front","O1",28.0,8.0,0.0,180.0,false),GeometryObject.Arc("back","O1",28.0,8.0,180.0,180.0,true),
            GeometryObject.Edge("left","segment","LT","LB"),GeometryObject.Edge("right","segment","RT","RB"),GeometryObject.Edge("axis","dashed_line","O","O1"))
        return GeometryValidation.validate(GeometryScene(100.0,100.0,"oblique",true,if(topRadius==28.0)"Cylinder — schematic" else "Frustum — schematic",objects))
    }
    fun cone(): GeometryScene {
        val apexY=15.0;val centerY=78.0;val rx=30.0;val ry=9.0;val h=centerY-apexY
        // Generators touch the base ellipse at the tangent points from the apex, not at its horizontal extremes.
        val tangentY=centerY-ry*ry/h;val tangentX=rx*sqrt(1-(ry/h)*(ry/h))
        // Visible base: the near side of the ellipse between the two tangent points.
        val t=asin(ry/h)*180/PI
        return GeometryValidation.validate(GeometryScene(100.0,100.0,"oblique",true,"Cone — schematic",listOf(
            GeometryObject.Point("S",50.0,apexY,"S"),GeometryObject.Point("O",50.0,centerY,"O"),GeometryObject.Point("A",50-tangentX,tangentY),GeometryObject.Point("B",50+tangentX,tangentY),
            GeometryObject.Edge("SA","segment","S","A"),GeometryObject.Edge("SB","segment","S","B"),GeometryObject.Edge("SO","hidden_edge","S","O"),
            GeometryObject.Arc("front","O",rx,ry,-t,180.0+2*t,false),GeometryObject.Arc("back","O",rx,ry,180.0+t,180.0-2*t,true))))
    }
    fun sphere()=GeometryValidation.validate(GeometryScene(100.0,100.0,"oblique",true,"Sphere — schematic",listOf(
        GeometryObject.Point("O",50.0,50.0,"O"),GeometryObject.Circle("sphere","O",32.0),GeometryObject.Arc("front","O",32.0,9.0,0.0,180.0,false),GeometryObject.Arc("back","O",32.0,9.0,180.0,180.0,true))))
    fun circle()=GeometryValidation.validate(GeometryScene(100.0,100.0,"2d",true,"Circle with diameter AB",listOf(GeometryObject.Point("O",50.0,50.0,"O"),GeometryObject.Point("A",20.0,50.0,"A"),GeometryObject.Point("B",80.0,50.0,"B"),GeometryObject.Circle("circle","O",30.0),GeometryObject.Edge("AB","segment","A","B")),listOf(GeometryConstraint("point_on_circle","A","circle",null,"given"),GeometryConstraint("point_on_circle","B","circle",null,"given"))))
    fun icosahedron(): GeometryScene {
        val p=(1+sqrt(5.0))/2
        val vertices=mutableListOf<V>()
        for(a in listOf(-1.0,1.0))for(b in listOf(-1.0,1.0)) { vertices.add(V(0.0,a,b*p));vertices.add(V(a,b*p,0.0));vertices.add(V(b*p,0.0,a)) }
        fun connected(a: Int,b: Int): Boolean { val d=vertices[a]-vertices[b];return abs(d.dot(d)-4)<1e-6 }
        val faces=mutableListOf<List<Int>>()
        for(a in vertices.indices)for(b in a+1 until vertices.size)for(c in b+1 until vertices.size)if(connected(a,b)&&connected(b,c)&&connected(a,c))faces.add(listOf(a,b,c))
        check(faces.size==20)
        return solid(vertices,faces,"Icosahedron")
    }
}
