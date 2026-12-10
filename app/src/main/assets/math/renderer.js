'use strict';
(() => {
  const cache = new Map();
  const options = (displayMode) => ({displayMode, output:'htmlAndMathml', throwOnError:true, trust:false, strict:()=>false, maxSize:8, maxExpand:200, macros:{}});
  function equation(source, display, fallback) {
    const node=document.createElement(display ? 'div' : 'span'); node.className=display?'equation':'inline-equation';
    try {
      if(source.length>4000 || /\\(?:html[A-Za-z]*|href|url|includegraphics|def|gdef|edef|newcommand|renewcommand|let|csname|input|write|require|class|style)\b/.test(source))throw Error('unsupported');
      const key=(display?'D:':'I:')+source;
      let html=cache.get(key);
      if(html===undefined){html=katex.renderToString(source,options(display));cache.set(key,html);if(cache.size>48)cache.delete(cache.keys().next().value);}
      // The only innerHTML source is local KaTeX output with trust:false, never model HTML.
      node.innerHTML=html;
    } catch (_) {node.className='fallback';node.textContent=fallback||'Formula unavailable. Read the explanation or text answer.';}
    return node;
  }
  function mixedText(container,text){
    const expression=/\$([^$\n]+)\$|\\\(([\s\S]*?)\\\)|\\\[([\s\S]*?)\\\]/g;let last=0;let match;
    while((match=expression.exec(text))!==null){container.appendChild(document.createTextNode(text.slice(last,match.index)));container.appendChild(equation(match[1]||match[2]||match[3],!!match[3],''));last=expression.lastIndex;}
    container.appendChild(document.createTextNode(text.slice(last)));
  }
  window.visionMathRender = (payload) => {
    const root=document.getElementById('content');root.replaceChildren();
    const explanation=document.createElement('div');explanation.className='explanation';mixedText(explanation,String(payload.explanation||''));root.appendChild(explanation);
    if(payload.latex){root.appendChild(equation(String(payload.latex),true,String(payload.fallback||'')));const note=document.createElement('div');note.className='notice';note.textContent='Long formula: select FORMULA LEFT / RIGHT.';root.appendChild(note);}
    if(!payload.latex){const plain=document.createElement('div');plain.className='fallback';plain.textContent=String(payload.fallback||'');root.appendChild(plain);}
    if(payload.secondary)root.appendChild(equation(String(payload.secondary),true,String(payload.secondaryFallback||'')));
    return {ready:true};
  };
  // Chat-style result feed: diagram, drawing steps, solution, answer. Every text goes through textContent or local
  // KaTeX (trust:false); the only image accepted is a base64 PNG produced natively from the diagram view.
  window.visionMathFeed = (blocks) => {
    const root=document.getElementById('content');root.replaceChildren();document.body.classList.add('feed');
    (Array.isArray(blocks)?blocks:[]).slice(0,400).forEach((b)=>{
      const kind=String(b&&b.t||'');let node;
      if(kind==='h'){node=document.createElement('div');node.className='feed-h';node.textContent=String(b.text||'');}
      else if(kind==='title'){node=document.createElement('div');node.className='feed-title';node.textContent=String(b.text||'');}
      else if(kind==='img'){const src=String(b.src||'');if(!/^data:image\/png;base64,[A-Za-z0-9+\/=]+$/.test(src))return;node=document.createElement('img');node.className='feed-img';node.alt='diagram';node.src=src;}
      else if(kind==='li'){node=document.createElement('div');node.className='feed-li';const n=document.createElement('span');n.className='feed-n';n.textContent=String(b.n||'')+'.';node.appendChild(n);const body=document.createElement('span');mixedText(body,String(b.text||''));node.appendChild(body);}
      else if(kind==='eq'){node=document.createElement('div');node.className='feed-eq';node.appendChild(String(b.latex||'')?equation(String(b.latex),false,String(b.fallback||'')):Object.assign(document.createElement('span'),{textContent:String(b.fallback||'')}));}
      else if(kind==='answer'){node=document.createElement('div');node.className='feed-answer';if(b.latex)node.appendChild(equation(String(b.latex),false,String(b.fallback||'')));const t=document.createElement('div');t.className='feed-answer-text';mixedText(t,String(b.text||b.fallback||''));node.appendChild(t);}
      else if(kind==='given'){node=document.createElement('div');node.className='feed-given';mixedText(node,String(b.text||''));}
      else if(kind==='small'){node=document.createElement('div');node.className='notice';mixedText(node,String(b.text||''));}
      else {node=document.createElement('div');node.className='explanation';mixedText(node,String(b.text||''));}
      root.appendChild(node);
    });
    const end=document.createElement('div');end.className='feed-end';end.textContent=String(window.visionFeedEndText||'▼');root.appendChild(end);
    window.scrollTo(0,0);
    return {ready:true};
  };
  window.visionFeedScroll = (direction) => {
    const page=Math.max(80,Math.round(window.innerHeight*0.85));
    window.scrollBy(0,(Number(direction)>0?1:-1)*page);
    const max=document.documentElement.scrollHeight-window.innerHeight;
    return {top:window.scrollY<=2,end:window.scrollY>=max-2};
  };
  window.visionMathPan = (delta) => {document.querySelectorAll('.equation').forEach(node=>node.scrollBy({left:Number(delta)||0,behavior:'auto'}));return true;};
  window.visionMathScroll = (delta) => {window.scrollBy(0,Number(delta)||0);return true;};
})();
