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
    private var cached:Bitmap?=null
    private fun clearCache(){cached?.recycle();cached=null}
    private var highlights=emptySet<String>()
    private var transform=DiagramTransform(1.0,0.0,0.0)
    private var points=emptyMap<String,PointF>()
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(0,255,102);style=Paint.Style.STROKE;strokeWidth=2f }
    private val text=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(0,255,102);textSize=20*resources.displayMetrics.scaledDensity;typeface=Typeface.MONOSPACE }
    private val dash=DashPathEffect(floatArrayOf(8f,6f),0f)
    fun setScene(value: GeometryScene?, selected: List<String> = emptyList()) {
        if(scene===value&&highlights==selected.toSet())return
        clearCache();scene=value?.let(GeometryValidation::validate);highlights=selected.toSet();rebuild();invalidate()
        contentDescription=value?.description ?: "Diagram omitted: insufficient or inconsistent information"
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) { clearCache();rebuild() }
    override fun onDetachedFromWindow(){clearCache();super.onDetachedFromWindow()}
    private fun rebuild() {
        val s=scene ?: return
        transform=DiagramTransform.fit(s,width.toDouble(),height.toDouble(),28*resources.displayMetrics.density.toDouble())
        points=s.objects.filterIsInstance<GeometryObject.Point>().associate { p-> val q=transform.map(p.x,p.y);p.id to PointF(q.first.toFloat(),q.second.toFloat()) }
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas);if(width<=0||height<=0)return
        val image=cached ?: Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).also { drawScene(Canvas(it));cached=it }
        canvas.drawBitmap(image,0f,0f,null)
    }
    private fun drawScene(canvas:Canvas) {
        canvas.drawColor(Color.BLACK)
        val s=scene ?: run { canvas.drawText("NO RELIABLE DIAGRAM",12f,32f,text);return }
        val objects=s.objects.associateBy { it.id }
        fun p(id: String)=points.getValue(id)
        fun style(id: String,dashed: Boolean=false) { paint.pathEffect=if(dashed)dash else null;paint.strokeWidth=if(id in highlights)4f else 2f;paint.color=if(id in highlights)Color.WHITE else Color.rgb(0,255,102) }
        fun line(a: PointF,b: PointF) { canvas.drawLine(a.x,a.y,b.x,b.y,paint) }
        fun clipped(a: PointF,b: PointF,ray: Boolean) {
            val dx=b.x-a.x;val dy=b.y-a.y;var lo=if(ray)0f else -Float.MAX_VALUE;var hi=Float.MAX_VALUE
            fun bound(start: Float,delta: Float,min: Float,max: Float): Boolean {
                if(abs(delta)<1e-6)return start in min..max
                val x=(min-start)/delta;val y=(max-start)/delta;lo=maxOf(lo,minOf(x,y));hi=minOf(hi,maxOf(x,y));return lo<=hi
            }
            if(bound(a.x,dx,12f,width-12f)&&bound(a.y,dy,12f,height-12f)) {
                val end=PointF(a.x+hi*dx,a.y+hi*dy);line(PointF(a.x+lo*dx,a.y+lo*dy),end)
                if(ray){val d=hypot(dx,dy);val ux=dx/d;val uy=dy/d;line(end,PointF(end.x-ux*9-uy*5,end.y-uy*9+ux*5));line(end,PointF(end.x-ux*9+uy*5,end.y-uy*9-ux*5))}
            }
        }
        s.objects.forEach { o-> style(o.id);when(o) {
            is GeometryObject.Edge -> { style(o.id,o.kind in setOf("hidden_edge","dashed_line")); if(o.kind=="highlighted_edge")paint.strokeWidth=4f; if(o.kind in setOf("line","ray"))clipped(p(o.from),p(o.to),o.kind=="ray") else line(p(o.from),p(o.to)) }
            is GeometryObject.Polygon -> { val path=Path();o.vertices.forEachIndexed { i,id->val a=p(id);if(i==0)path.moveTo(a.x,a.y)else path.lineTo(a.x,a.y) };path.close();canvas.drawPath(path,paint) }
            is GeometryObject.Circle -> { val c=p(o.center);canvas.drawCircle(c.x,c.y,(o.radius*transform.scale).toFloat(),paint) }
            is GeometryObject.Arc -> { style(o.id,o.dashed);val c=p(o.center);val rx=(o.rx*transform.scale).toFloat();val ry=(o.ry*transform.scale).toFloat();canvas.drawArc(RectF(c.x-rx,c.y-ry,c.x+rx,c.y+ry),o.start.toFloat(),o.sweep.toFloat(),false,paint) }
            is GeometryObject.Angle -> {
                val v=p(o.vertex);val a=p(o.from);val b=p(o.to);val ux=a.x-v.x;val uy=a.y-v.y;val wx=b.x-v.x;val wy=b.y-v.y
                val radius=minOf(24f*resources.displayMetrics.density,hypot(ux,uy)*.22f,hypot(wx,wy)*.22f)
                if(o.right) { val x=ux/hypot(ux,uy)*radius;val y=uy/hypot(ux,uy)*radius;val xx=wx/hypot(wx,wy)*radius;val yy=wy/hypot(wx,wy)*radius;val path=Path();path.moveTo(v.x+x,v.y+y);path.lineTo(v.x+x+xx,v.y+y+yy);path.lineTo(v.x+xx,v.y+yy);canvas.drawPath(path,paint) }
                else { var start=atan2(uy,ux)*180/PI;var sweep=(atan2(wy,wx)*180/PI-start+360)%360;if(sweep>180){start+=sweep;sweep=360-sweep};canvas.drawArc(RectF(v.x-radius,v.y-radius,v.x+radius,v.y+radius),start.toFloat(),sweep.toFloat(),false,paint) }
            }
            is GeometryObject.Mark -> { val edge=objects[o.target] as GeometryObject.Edge;val a=p(edge.from);val b=p(edge.to);val d=hypot(b.x-a.x,b.y-a.y);val ux=(b.x-a.x)/d;val uy=(b.y-a.y)/d
                repeat(o.count) { index->val shift=(index-(o.count-1)/2f)*7;val x=(a.x+b.x)/2+shift*ux;val y=(a.y+b.y)/2+shift*uy
                    if(o.kind=="equal_mark")line(PointF(x-uy*5,y+ux*5),PointF(x+uy*5,y-ux*5))
                    else { line(PointF(x-ux*5-uy*4,y-uy*5+ux*4),PointF(x+ux*3,y+uy*3));line(PointF(x-ux*5+uy*4,y-uy*5-ux*4),PointF(x+ux*3,y+uy*3)) }
                }
            }
            is GeometryObject.Axes -> { for(end in listOf(o.xEnd,o.yEnd)) { val a=p(o.origin);val b=p(end);line(a,b);val d=hypot(b.x-a.x,b.y-a.y);val ux=(b.x-a.x)/d;val uy=(b.y-a.y)/d;line(b,PointF(b.x-ux*9-uy*5,b.y-uy*9+ux*5));line(b,PointF(b.x-ux*9+uy*5,b.y-uy*9-ux*5)) } }
            is GeometryObject.Point -> { paint.style=Paint.Style.FILL;canvas.drawCircle(p(o.id).x,p(o.id).y,3f,paint);paint.style=Paint.Style.STROKE }
            is GeometryObject.Label -> Unit
        } }
        val occupied=mutableListOf<LabelBox>()
        fun label(at: PointF,value: String) {
            val shown=TextUtils.ellipsize(value,text,(width*.42f).coerceAtLeast(20f),TextUtils.TruncateAt.END).toString()
            val box=DiagramLabels.place(at.x.toDouble(),at.y.toDouble(),text.measureText(shown).toDouble(),(text.fontMetrics.bottom-text.fontMetrics.top).toDouble(),width.toDouble(),height.toDouble(),occupied)
            occupied.add(box);val bg=Paint().apply { color=Color.BLACK };canvas.drawRect(box.x.toFloat()-2,box.y.toFloat()-2,(box.x+box.width+2).toFloat(),(box.y+box.height+2).toFloat(),bg)
            canvas.drawText(shown,box.x.toFloat(),(box.y-text.fontMetrics.top).toFloat(),text)
        }
        s.objects.forEach { o->when(o) {
            is GeometryObject.Point -> o.label?.let { label(p(o.id),it) }
            is GeometryObject.Label -> { val target=objects[o.target];val at=when(target){is GeometryObject.Point->p(target.id);is GeometryObject.Edge->PointF((p(target.from).x+p(target.to).x)/2,(p(target.from).y+p(target.to).y)/2);is GeometryObject.Circle->p(target.center);else->null};at?.let { label(PointF(it.x+(o.dx*transform.scale).toFloat(),it.y+(o.dy*transform.scale).toFloat()),o.text) } }
            is GeometryObject.Angle -> o.label?.let { label(p(o.vertex),it) }
            else -> Unit
        } }
    }
}
