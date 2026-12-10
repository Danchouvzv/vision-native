#!/usr/bin/env node
// Real bundled KaTeX and renderer DOM-contract tests; no browser/hardware claim.
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const assets=path.resolve(__dirname,'../app/src/main/assets/math');
const katex=require(path.join(assets,'vendor/katex.min.js'));let count=0;
function test(name,fn){fn();count++;console.log('PASS '+name);}
const formulas=[String.raw`x^2+y^2=r^2`,String.raw`\sqrt{a^2+b^2}`,String.raw`\frac{a+b}{c+d}`,String.raw`\sin^2(x)+\cos^2(x)=1`,String.raw`\int_0^1 x^2\,dx`,String.raw`S=\pi r(r+l)`,String.raw`V=\frac13\pi r^2h`,String.raw`\angle ABC=60^\circ`,String.raw`x=\frac{-b\pm\sqrt{b^2-4ac}}{2a}`,String.raw`\sqrt[3]{1+\sqrt{a+\frac{1}{x}}}`,String.raw`\begin{aligned}AC^2&=6^2+8^2\\ AC&=10\text{ см}\end{aligned}`,String.raw`\sum_{i=1}^{n}a_i+\vec{AB}`];
for(const [i,tex] of formulas.entries())test('real offline KaTeX typesetting fixture '+(i+1),()=>{const h=katex.renderToString(tex,{throwOnError:true,trust:false,maxExpand:200,maxSize:8});assert(h.includes('katex-html'));assert(h.includes('<math'));assert(!h.includes('katex-error'));});
test('invalid LaTeX produces renderer error',()=>assert.throws(()=>katex.renderToString(String.raw`\frac{1}{`,{throwOnError:true})));
test('CSS references only bundled fonts',()=>{const css=fs.readFileSync(path.join(assets,'vendor/katex.min.css'),'utf8');const urls=[...css.matchAll(/url\(([^)]+)\)/g)].map(x=>x[1].replaceAll(/["']/g,''));assert(urls.length>40);urls.forEach(u=>{assert(!/^(https?:|\/\/|data:)/.test(u));assert(fs.existsSync(path.join(assets,'vendor',u)));});});
test('all page dependencies local and CSP prevents requests',()=>{const h=fs.readFileSync(path.join(assets,'index.html'),'utf8');assert(h.includes("connect-src 'none'"));assert(!/https?:|cdn|javascript:/i.test(h));assert(fs.existsSync(path.join(assets,'vendor/LICENSE')));});
class Node {constructor(tag='text',text=''){this.tag=tag;this.textContent=text;this.children=[];this.innerHTML='';}appendChild(n){this.children.push(n);return n;}replaceChildren(){this.children=[];}scrollBy(){}}
const root=new Node('main');const sandbox={window:{scrollBy(){}},document:{createElement:t=>new Node(t),createTextNode:t=>new Node('text',t),getElementById:()=>root,querySelectorAll:()=>[]},katex};
vm.runInNewContext(fs.readFileSync(path.join(assets,'renderer.js'),'utf8'),sandbox);
test('card renders inline/block math without executing explanation HTML',()=>{const r=sandbox.window.visionMathRender({explanation:'<img onerror=evil> inline $x^2$',latex:String.raw`\frac12`,fallback:'1/2'});assert(r.ready);assert.equal(root.children[0].children[0].textContent,'<img onerror=evil> inline ');assert(root.children[1].innerHTML.includes('katex-html'));});
test('dangerous macro uses text fallback',()=>{sandbox.window.visionMathRender({latex:String.raw`\href{https://evil.invalid}{x}`,fallback:'formula unavailable'});assert.equal(root.children[1].textContent,'formula unavailable');assert.equal(root.children[1].innerHTML,'');});
test('invalid formula preserves readable fallback',()=>{sandbox.window.visionMathRender({latex:String.raw`\frac{`,fallback:'readable answer'});assert.equal(root.children[1].textContent,'readable answer');});
test('cached formulas produce identical formatted output',()=>{const p={latex:String.raw`\sqrt{x_1^2}`,fallback:'root'};sandbox.window.visionMathRender(p);const h=root.children[1].innerHTML;sandbox.window.visionMathRender(p);assert.equal(root.children[1].innerHTML,h);});
test('empty LaTeX retains actual text answer',()=>{sandbox.window.visionMathRender({latex:'',fallback:'AC = 10 см'});assert(root.children.some(n=>n.textContent==='AC = 10 см'));});
test('plain answer cannot execute HTML',()=>{sandbox.window.visionMathRender({latex:'',fallback:'<script>fixture</script>'});const n=root.children.find(n=>n.textContent==='<script>fixture</script>');assert(n);assert.equal(n.innerHTML,'');});
test('secondary formula survives plain-text final answer',()=>{sandbox.window.visionMathRender({latex:'',fallback:'10 cm',secondary:String.raw`AC^2=AB^2+BC^2`,secondaryFallback:'Pythagoras'});assert(root.children.some(n=>n.textContent==='10 cm'));assert(root.children.some(n=>n.innerHTML.includes('katex-html')));});
console.log(count+' offline rendering checks passed (Node KaTeX + DOM contract, not Android WebView)');
