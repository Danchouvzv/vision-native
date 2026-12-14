package com.visionnative.glasses.geometry

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import kotlin.math.*

/** Bounded validated declarative scene; no script, remote image or geometry inference in onDraw. */
class GeometryDiagramView(context: Context) : View(context) {
    private var scene: GeometryScene?=null
    private var cached: Bitmap?=null
    private fun clearCache() { cached?.recycle(); cached=null }
    private var highlights=emptySet<String>()
    private var transform=DiagramTransform(1.0,0.0,0.0)
    private var points=emptyMap<String,PointF>()
    private val dp=resources.displayMetrics.density
    private val bright=Color.rgb(0,255,102)
    private val dimmed=Color.rgb(0,140,58)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=bright;style=Paint.Style.STROKE;strokeWidth=2*dp;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND }
    private val text=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color=bright;textSize=20*resources.displayMetrics.scaledDensity;typeface=Typeface.MONOSPACE }
    private val labelBackground=Paint().apply { color=Color.BLACK }
    private val dash=DashPathEffect(floatArrayOf(7*dp,5*dp),0f)

    /** Scene whose extent fixes the scale, so progressive DRAW steps do not jump in size. */
    private var frame: GeometryScene?=null
    fun setScene(value: GeometryScene?, selected: List<String> = emptyList(), frameScene: GeometryScene? = null) {
        if(scene===value&&highlights==selected.toSet()&&frame===frameScene)return
        frame=frameScene
        clearCache()
        // Scenes arrive validated; a defect here must degrade to the readable fallback, never crash the panel.
        scene=value?.let { runCatching { GeometryValidation.validate(it) }.getOrNull() }
        highlights=selected.toSet();rebuild();invalidate()
        contentDescription=scene?.description ?: "Diagram omitted: insufficient or inconsistent information"
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) { super.onSizeChanged(w,h,oldw,oldh);clearCache();runCatching{rebuild()} }
    override fun onDetachedFromWindow() { clearCache();super.onDetachedFromWindow() }
    private fun labelHeight()=(text.fontMetrics.bottom-text.fontMetrics.top).toDouble()
    private fun rebuild() {
        val s=scene ?: return
        // Room for one label line on every side of the figure.
        val padding=max(28.0*dp,labelHeight()+10*dp)
        transform=DiagramTransform.fitContent(frame ?: s,width.toDouble(),height.toDouble(),padding)
        points=s.objects.filterIsInstance<GeometryObject.Point>().associate { p-> val q=transform.map(p.x,p.y);p.id to PointF(q.first.toFloat(),q.second.toFloat()) }
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas);if(width<=0||height<=0)return
        // A drawing defect must show a message, never close the app.
        try{
            val image=cached ?: Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).also { drawScene(Canvas(it));cached=it }
            canvas.drawBitmap(image,0f,0f,null)
        }catch(e:Exception){
            com.visionnative.glasses.util.Diagnostics.failure("DIAGRAM_DRAW_FAILED","DRAWING",e);clearCache()
            canvas.drawText("DIAGRAM ERROR: ${e.javaClass.simpleName.take(40)}",8f,text.textSize*1.5f,text)
        }
    }

    /** Fills below strokes, hidden lines below visible ones, markings above lines, vertices on top; step highlights above everything. */
    private fun layer(o: GeometryObject): Int=when(o) {
        is GeometryObject.Polygon,is GeometryObject.Circle,is GeometryObject.Axes -> 0
        is GeometryObject.Curve -> 2
        is GeometryObject.Edge -> if(o.kind in setOf("hidden_edge","dashed_line"))1 else 2
        is GeometryObject.Arc -> if(o.dashed)1 else 2
        is GeometryObject.Angle,is GeometryObject.Mark -> 3
        is GeometryObject.Point -> 4
        is GeometryObject.Label -> 5
    }

    private fun drawScene(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val s=scene ?: run {
            val message="NO RELIABLE DIAGRAM";canvas.drawText(message,((width-text.measureText(message))/2).coerceAtLeast(12f),height/2f,text);return
        }
        val objects=s.objects.associateBy { it.id }
        val focus=highlights.any { it in objects }
        fun p(id: String)=points.getValue(id)
        fun style(id: String,dashed: Boolean=false,weight: Float=1f) {
            val lit=id in highlights
            paint.pathEffect=if(dashed)dash else null
            paint.strokeWidth=(if(lit)3.5f else 2f)*dp*weight
            paint.color=when { lit->Color.WHITE; focus->dimmed; else->bright }
        }
        fun line(a: PointF,b: PointF) { canvas.drawLine(a.x,a.y,b.x,b.y,paint) }
        fun arrowHead(end: PointF,ux: Float,uy: Float) {
            val back=9*dp;val side=5*dp;val previous=paint.pathEffect;paint.pathEffect=null
            line(end,PointF(end.x-ux*back-uy*side,end.y-uy*back+ux*side));line(end,PointF(end.x-ux*back+uy*side,end.y-uy*back-ux*side))
            paint.pathEffect=previous
        }
        fun clipped(a: PointF,b: PointF,ray: Boolean) {
            val margin=6*dp;val dx=b.x-a.x;val dy=b.y-a.y;var lo=if(ray)0f else -Float.MAX_VALUE;var hi=Float.MAX_VALUE
            fun bound(start: Float,delta: Float,min: Float,max: Float): Boolean {
                if(abs(delta)<1e-6)return start in min..max
                val x=(min-start)/delta;val y=(max-start)/delta;lo=maxOf(lo,minOf(x,y));hi=minOf(hi,maxOf(x,y));return lo<=hi
            }
            if(bound(a.x,dx,margin,width-margin)&&bound(a.y,dy,margin,height-margin)) {
                val end=PointF(a.x+hi*dx,a.y+hi*dy);line(PointF(a.x+lo*dx,a.y+lo*dy),end)
                if(ray){val d=hypot(dx,dy);arrowHead(end,dx/d,dy/d)}
            }
        }
        fun angleRadius(v: PointF,a: PointF,b: PointF,preferred: Float)=minOf(preferred,hypot(a.x-v.x,a.y-v.y)*.3f,hypot(b.x-v.x,b.y-v.y)*.3f)

        s.objects.sortedBy { layer(it)+if(it.id in highlights)10 else 0 }.forEach { o-> style(o.id);when(o) {
            is GeometryObject.Edge -> {
                style(o.id,o.kind in setOf("hidden_edge","dashed_line"),if(o.kind=="highlighted_edge")1.75f else 1f)
                if(o.kind in setOf("line","ray"))clipped(p(o.from),p(o.to),o.kind=="ray") else line(p(o.from),p(o.to))
            }
            is GeometryObject.Polygon -> { val path=Path();o.vertices.forEachIndexed { i,id->val a=p(id);if(i==0)path.moveTo(a.x,a.y)else path.lineTo(a.x,a.y) };path.close();canvas.drawPath(path,paint) }
            is GeometryObject.Circle -> { val c=p(o.center);canvas.drawCircle(c.x,c.y,(o.radius*transform.scale).toFloat(),paint) }
            is GeometryObject.Arc -> {
                style(o.id,o.dashed);val c=p(o.center);val rx=(o.rx*transform.scale).toFloat();val ry=(o.ry*transform.scale).toFloat()
                canvas.drawArc(RectF(c.x-rx,c.y-ry,c.x+rx,c.y+ry),o.start.toFloat(),o.sweep.toFloat(),false,paint)
            }
            is GeometryObject.Angle -> {
                style(o.id,weight=.8f)
                val v=p(o.vertex);val a=p(o.from);val b=p(o.to);val ux=a.x-v.x;val uy=a.y-v.y;val wx=b.x-v.x;val wy=b.y-v.y
                val lu=hypot(ux,uy);val lw=hypot(wx,wy)
                if(o.right) {
                    // Parallelogram corner: square on a 2D figure, the projected right angle on a 3D schematic.
                    val r=angleRadius(v,a,b,13*dp);val x=ux/lu*r;val y=uy/lu*r;val xx=wx/lw*r;val yy=wy/lw*r
                    val path=Path();path.moveTo(v.x+x,v.y+y);path.lineTo(v.x+x+xx,v.y+y+yy);path.lineTo(v.x+xx,v.y+yy);canvas.drawPath(path,paint)
                } else {
                    val r=angleRadius(v,a,b,22*dp)
                    var start=atan2(uy,ux)*180/PI;var sweep=(atan2(wy,wx)*180/PI-start+360)%360
                    if(sweep>180){start+=sweep;sweep=360-sweep}
                    canvas.drawArc(RectF(v.x-r,v.y-r,v.x+r,v.y+r),start.toFloat(),sweep.toFloat(),false,paint)
                }
            }
            is GeometryObject.Mark -> {
                style(o.id,weight=.9f)
                val edge=objects[o.target] as GeometryObject.Edge;val a=p(edge.from);val b=p(edge.to);val d=hypot(b.x-a.x,b.y-a.y);val ux=(b.x-a.x)/d;val uy=(b.y-a.y)/d
                val spacing=4*dp;val tick=5*dp
                repeat(o.count) { index->val shift=(index-(o.count-1)/2f)*spacing*(if(o.kind=="equal_mark")1f else 1.6f);val x=(a.x+b.x)/2+shift*ux;val y=(a.y+b.y)/2+shift*uy
                    if(o.kind=="equal_mark")line(PointF(x-uy*tick,y+ux*tick),PointF(x+uy*tick,y-ux*tick))
                    else { line(PointF(x-ux*tick-uy*tick*.8f,y-uy*tick+ux*tick*.8f),PointF(x+ux*tick*.6f,y+uy*tick*.6f));line(PointF(x-ux*tick+uy*tick*.8f,y-uy*tick-ux*tick*.8f),PointF(x+ux*tick*.6f,y+uy*tick*.6f)) }
                }
            }
            is GeometryObject.Axes -> {
                val a=p(o.origin)
                for(end in listOf(o.xEnd,o.yEnd)) { val b=p(end);line(a,b);val d=hypot(b.x-a.x,b.y-a.y);arrowHead(b,(b.x-a.x)/d,(b.y-a.y)/d) }
            }
            is GeometryObject.Curve -> {
                style(o.id,o.dashed,1.2f);val path=Path()
                o.xs.indices.forEach { i-> val (x,y)=transform.map(o.xs[i],o.ys[i]);if(i==0)path.moveTo(x.toFloat(),y.toFloat()) else path.lineTo(x.toFloat(),y.toFloat()) }
                canvas.drawPath(path,paint)
            }
            is GeometryObject.Point -> { paint.style=Paint.Style.FILL;canvas.drawCircle(p(o.id).x,p(o.id).y,(if(o.id in highlights)4.5f else 3f)*dp,paint);paint.style=Paint.Style.STROKE }
            is GeometryObject.Label -> Unit
        } }
        paint.pathEffect=null
        drawLabels(canvas,s,objects)
    }

    private fun drawLabels(canvas: Canvas,s: GeometryScene,objects: Map<String,GeometryObject>) {
        fun p(id: String)=points.getValue(id)
        val vw=width.toDouble();val vh=height.toDouble()
        val occupied=mutableListOf<LabelBox>()
        // Vertices stay visible: labels are pushed off every point marker.
        val keepOut=6.0*dp
        points.values.forEach { occupied.add(LabelBox(it.x-keepOut,it.y-keepOut,2*keepOut,2*keepOut)) }
        val directions=LabelDirections(s,points.mapValues { (_,v)-> v.x.toDouble() to v.y.toDouble() })
        val strokes=DiagramObstacles.segments(s,points.mapValues { (_,v)-> v.x.toDouble() to v.y.toDouble() },transform.scale) { x,y-> transform.map(x,y) }
        fun outward(id: String)=directions.outward(id)
        fun bisector(angle: GeometryObject.Angle)=directions.bisector(angle)
        val leader=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=dimmed;style=Paint.Style.STROKE;strokeWidth=1.2f*dp }
        fun draw(anchor: PointF,direction: Pair<Double,Double>,gap: Double,value: String,dx: Double=0.0,dy: Double=0.0,along: List<PointF> = emptyList(),own: DoubleArray?=null) {
            val shown=TextUtils.ellipsize(value,text,(width*.42f).coerceAtLeast(20f),TextUtils.TruncateAt.END).toString()
            // Explicit offsets are scene units; cap them so zooming a small figure cannot fling a label away.
            val limit=40.0*dp
            val ox=(dx*transform.scale).coerceIn(-limit,limit);val oy=(dy*transform.scale).coerceIn(-limit,limit)
            val anchors=(listOf(anchor)+along).map { it.x+ox to it.y+oy }
            val ownStroke=own?.let { o-> strokes.firstOrNull { it.contentEquals(o) } }
            val box=DiagramLabels.placeAlong(anchors,direction.first,direction.second,gap,text.measureText(shown).toDouble(),labelHeight(),vw,vh,occupied,strokes,3.0*dp,ownStroke)
            occupied.add(box)
            // A label pushed away from its target gets a thin leader line so it cannot be read as another element's label.
            val (lx,ly)=anchors.minBy { (x,y)-> hypot(box.x+box.width/2-x,box.y+box.height/2-y) }
            if(DiagramLabels.needsLeader(box,lx,ly,labelHeight())){
                val ex=lx.coerceIn(box.x,box.x+box.width);val ey=ly.coerceIn(box.y,box.y+box.height)
                canvas.drawLine(ex.toFloat(),ey.toFloat(),lx.toFloat(),ly.toFloat(),leader);leader.style=Paint.Style.FILL;canvas.drawCircle(lx.toFloat(),ly.toFloat(),2*dp,leader);leader.style=Paint.Style.STROKE
            }
            canvas.drawRect(box.x.toFloat()-2,box.y.toFloat()-2,(box.x+box.width+2).toFloat(),(box.y+box.height+2).toFloat(),labelBackground)
            canvas.drawText(shown,box.x.toFloat(),(box.y-text.fontMetrics.top).toFloat(),text)
        }
        val labelled=s.objects.filterIsInstance<GeometryObject.Label>().map { it.target to it.text.trim() }.toSet()
        // Beyond the vertex keep-out square plus label spacing (3dp), so a label right beside its point is not penalised.
        val gap=keepOut+4*dp
        // Vertex names first: they are the most important and get the preferred outside positions.
        s.objects.filterIsInstance<GeometryObject.Point>().forEach { o->
            o.label?.takeIf { (o.id to it.trim()) !in labelled }?.let { draw(p(o.id),outward(o.id),gap,it) }
        }
        s.objects.forEach { o-> when(o) {
            is GeometryObject.Angle -> o.label?.let { val v=p(o.vertex);draw(v,bisector(o),angleGap(o)+gap,it) }
            is GeometryObject.Label -> when(val target=objects[o.target]) {
                is GeometryObject.Point -> draw(p(target.id),outward(target.id),gap,o.text,o.dx,o.dy)
                is GeometryObject.Edge -> {
                    // Midpoint preferred; slide along the edge when the middle is crowded.
                    val (mid,normal)=directions.edgeSide(target);val a=p(target.from);val b=p(target.to)
                    val along=listOf(.35f,.65f,.2f,.8f).map { t-> PointF(a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t) }
                    draw(PointF(mid.first.toFloat(),mid.second.toFloat()),normal,gap,o.text,o.dx,o.dy,along,doubleArrayOf(a.x.toDouble(),a.y.toDouble(),b.x.toDouble(),b.y.toDouble()))
                }
                is GeometryObject.Circle -> {
                    val c=p(target.center);val r=target.radius*transform.scale;val k=sqrt(.5)
                    draw(PointF((c.x+r*k).toFloat(),(c.y-r*k).toFloat()),k to -k,gap,o.text,o.dx,o.dy)
                }
                is GeometryObject.Arc -> {
                    val c=p(target.center);val (x,y)=ArcGeometry.point(c.x.toDouble(),c.y.toDouble(),target.rx*transform.scale,target.ry*transform.scale,target.start+target.sweep/2)
                    draw(PointF(x.toFloat(),y.toFloat()),(x-c.x) to (y-c.y),gap,o.text,o.dx,o.dy)
                }
                is GeometryObject.Angle -> draw(p(target.vertex),bisector(target),angleGap(target)+gap,o.text,o.dx,o.dy)
                is GeometryObject.Polygon -> {
                    val vs=target.vertices.map { p(it) }
                    draw(PointF(vs.map { it.x }.average().toFloat(),vs.map { it.y }.average().toFloat()),0.0 to 0.0,0.0,o.text,o.dx,o.dy)
                }
                else -> Unit
            }
            else -> Unit
        } }
    }
    private fun angleGap(o: GeometryObject.Angle): Double {
        val v=points.getValue(o.vertex);val a=points.getValue(o.from);val b=points.getValue(o.to)
        val r=minOf(if(o.right)13*dp else 22*dp,hypot(a.x-v.x,a.y-v.y)*.3f,hypot(b.x-v.x,b.y-v.y)*.3f).toDouble()
        // The right-angle square reaches √2·r along the bisector; clear its far corner.
        return if(o.right)r*1.45 else r
    }
}
