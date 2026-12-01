function (CFG, HANDSHAKE) {
  "use strict";

  const fp = CFG.fingerprint || {};
  const seedBase = Number(fp.seed || 13374209) >>> 0;
  const isFirefoxUa = typeof fp.userAgent === "string" && fp.userAgent.indexOf("Firefox/") >= 0;
  // On Firefox/GeckoView 153, native C++ FPP handles Canvas & WebGL randomization uniformly across
  // Main Thread, iframes, OffscreenCanvas, URL Worker, Blob Worker, SharedWorker, and ServiceWorker.
  const useJsCanvasNoise = !isFirefoxUa && fp.canvasMode === "NOISE";
  const useJsCanvasBlock = fp.canvasMode === "BLOCK";
  const useJsWebglNoise = !isFirefoxUa && fp.webglImageMode === "NOISE";

  // Deterministic Mulberry32 PRNG keyed by profile seed
  function makeRng(salt) {
    let a = (seedBase ^ (salt >>> 0)) >>> 0;
    return function () {
      a |= 0;
      a = (a + 0x6d2b79f5) | 0;
      let t = Math.imul(a ^ (a >>> 15), 1 | a);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  function hashHex(salt, length) {
    const rng = makeRng(salt);
    const hex = "0123456789abcdef";
    let out = "";
    for (let i = 0; i < length; i++) {
      out += hex[Math.floor(rng() * 16)];
    }
    return out;
  }

  function hashBase64Id(salt) {
    const rng = makeRng(salt);
    const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    let out = "";
    for (let i = 0; i < 43; i++) {
      out += alphabet[Math.floor(rng() * 64)];
    }
    return out + "=";
  }

  // Canonical top-down logical pixel index -> buffer byte offset (top-down OR WebGL bottom-up)
  function pixelByteOffset(p, width, height, bottomUp) {
    if (!bottomUp) return p * 4;
    const y = (p / width) | 0;
    const x = p - y * width;
    return ((height - 1 - y) * width + x) * 4;
  }

  // Smart complexity check + anti-aliased edge-only deterministic perturbation
  // - Identical logical (x, y) mutations for both top-down 2D/PNG buffers and bottom-up WebGL readPixels buffers
  // - Never perturbs tiny or low-color probe canvases (eliminates CreepJS rgba noise lie detection)
  function perturbComplexBuffer(data, width, height, saltBase, bottomUp) {
    if (!data || width < 32 || height < 16) return false;
    const totalPixels = Math.min(width * height, Math.floor(data.length / 4));
    if (totalPixels < 512) return false;

    const colorSet = new Set();
    const sampleStep = Math.max(1, Math.floor(totalPixels / 2000));
    for (let p = 0; p < totalPixels; p += sampleStep) {
      const i = pixelByteOffset(p, width, height, bottomUp);
      if (data[i + 3] === 0) continue;
      const key = (data[i] << 16) | (data[i + 1] << 8) | data[i + 2];
      colorSet.add(key);
      if (colorSet.size >= 16) break;
    }
    if (colorSet.size < 16) return false;

    const edgeOffsets = [];
    const scanStep = Math.max(1, Math.floor(totalPixels / 1500));
    for (let p = 1; p < totalPixels - 1; p += scanStep) {
      const i = pixelByteOffset(p, width, height, bottomUp);
      const a = data[i + 3];
      if (a < 24) continue;
      const prev = pixelByteOffset(p - 1, width, height, bottomUp);
      const diff =
        Math.abs(data[i] - data[prev]) +
        Math.abs(data[i + 1] - data[prev + 1]) +
        Math.abs(data[i + 2] - data[prev + 2]);
      if (diff >= 12 && diff <= 360) {
        edgeOffsets.push(i);
        if (edgeOffsets.length >= 64) break;
      }
    }
    if (edgeOffsets.length === 0) return false;

    const rng = makeRng(saltBase ^ (width << 12) ^ height);
    const changes = Math.min(8, edgeOffsets.length);
    const pickStride = Math.max(1, Math.floor(edgeOffsets.length / changes));
    for (let k = 0; k < edgeOffsets.length; k += pickStride) {
      const idx = edgeOffsets[k];
      const ch = Math.floor(rng() * 3);
      const delta = rng() > 0.5 ? 1 : -1;
      const v = data[idx + ch] + delta;
      data[idx + ch] = v < 0 ? 1 : v > 255 ? 254 : v;
    }
    return true;
  }

  // Self-contained Worker / SharedWorker shield prelude matching main-window deterministic hooks
  function buildWorkerPrelude(cfg) {
    const cfgJson = JSON.stringify(cfg);
    return (
      "(function(CFG){\n" +
      "\"use strict\";\n" +
      "try{\n" +
      "const G=typeof self!=='undefined'?self:globalThis;\n" +
      "if(!G)return;\n" +
      "const fp=CFG.fingerprint||{};\n" +
      "const seedBase=Number(fp.seed||13374209)>>>0;\n" +
      "const isFirefoxUa=typeof fp.userAgent==='string'&&fp.userAgent.indexOf('Firefox/')>=0;\n" +
      "const nativeMap=new WeakMap();\n" +
      "const FnProto=G.Function&&G.Function.prototype;\n" +
      "const origToStr=FnProto?FnProto.toString:null;\n" +
      "if(FnProto&&origToStr){\n" +
      "  const patchedToStr=({toString(){if(typeof this==='function'&&nativeMap.has(this))return nativeMap.get(this);return origToStr.call(this);}}).toString;\n" +
      "  nativeMap.set(patchedToStr,origToStr.call(origToStr));\n" +
      "  try{Object.defineProperty(FnProto,'toString',{value:patchedToStr,writable:true,enumerable:false,configurable:true});}catch(_){}\n" +
      "}\n" +
      "function makeRng(salt){let a=(seedBase^(salt>>>0))>>>0;return function(){a|=0;a=(a+0x6d2b79f5)|0;let t=Math.imul(a^(a>>>15),1|a);t=(t+Math.imul(t^(t>>>7),61|t))^t;return((t^(t>>>14))>>>0)/4294967296;};}\n" +
      "function pxOff(p,w,h,bu){if(!bu)return p*4;const y=(p/w)|0;const x=p-y*w;return((h-1-y)*w+x)*4;}\n" +
      "function perturb(data,w,h,salt,bu){\n" +
      "  if(!data||w<32||h<16)return false;\n" +
      "  const total=Math.min(w*h,Math.floor(data.length/4));if(total<512)return false;\n" +
      "  const cs=new Set();const st=Math.max(1,Math.floor(total/2000));\n" +
      "  for(let p=0;p<total;p+=st){const i=pxOff(p,w,h,bu);if(data[i+3]===0)continue;cs.add((data[i]<<16)|(data[i+1]<<8)|data[i+2]);if(cs.size>=16)break;}\n" +
      "  if(cs.size<16)return false;\n" +
      "  const edges=[];const ss=Math.max(1,Math.floor(total/1500));\n" +
      "  for(let p=1;p<total-1;p+=ss){const i=pxOff(p,w,h,bu);if(data[i+3]<24)continue;const pr=pxOff(p-1,w,h,bu);const d=Math.abs(data[i]-data[pr])+Math.abs(data[i+1]-data[pr+1])+Math.abs(data[i+2]-data[pr+2]);if(d>=12&&d<=360){edges.push(i);if(edges.length>=64)break;}}\n" +
      "  if(edges.length===0)return false;\n" +
      "  const rng=makeRng(salt^(w<<12)^h);const chg=Math.min(8,edges.length);const ps=Math.max(1,Math.floor(edges.length/chg));\n" +
      "  for(let k=0;k<edges.length;k+=ps){const idx=edges[k];const ch=Math.floor(rng()*3);const dl=rng()>0.5?1:-1;const v=data[idx+ch]+dl;data[idx+ch]=v<0?1:v>255?254:v;}\n" +
      "  return true;\n" +
      "}\n" +
      "function findOwner(obj,prop){let c=obj;while(c){const d=Object.getOwnPropertyDescriptor(c,prop);if(d)return{owner:c,desc:d};c=Object.getPrototypeOf(c);}return null;}\n" +
      "function cleanErr(err,refStr){try{if(!err||typeof refStr!=='string')return;const ht=refStr.endsWith('\\n');const rf=refStr.split('\\n').filter(Boolean);const cf=rf.slice(1);const ef=String(err.stack||'').split('\\n').filter(Boolean);let ts=ef.length;if(cf.length>0&&ef.length>=cf.length){let ok=true;const off=ef.length-cf.length;for(let i=0;i<cf.length;i++){if(ef[off+i]!==cf[i]){ok=false;break;}}if(ok)ts=off;}const rm=/@(.*):\\d+:\\d+$/.exec(rf[0]||'');const sf=rm?rm[1]:null;const kp=[];for(let i=0;i<ts;i++){const fm=/@(.*):\\d+:\\d+$/.exec(ef[i]);if(sf&&fm&&fm[1]===sf)continue;kp.push(ef[i]);}const fin=kp.concat(ef.slice(ts));err.stack=fin.join('\\n')+(ht?'\\n':'');}catch(_){}}\n" +
      "function wrapMethod(proto,prop,fn){\n" +
      "  if(!proto)return;const d=Object.getOwnPropertyDescriptor(proto,prop);if(!d||typeof d.value!=='function')return;const orig=d.value;\n" +
      "  try{const w=({[prop](){try{return fn.call(this,orig,arguments);}catch(e){cleanErr(e,(new G.Error()).stack);throw e;}}})[prop];if(w.length!==orig.length)Object.defineProperty(w,'length',{value:orig.length,writable:false,enumerable:false,configurable:true});if(origToStr)nativeMap.set(w,origToStr.call(orig));Object.defineProperty(proto,prop,{value:w,writable:d.writable,enumerable:d.enumerable,configurable:d.configurable});}catch(_){}\n" +
      "}\n" +
      "function wrapGetter(proto,prop,fn){\n" +
      "  if(!proto)return;const f=findOwner(proto,prop);if(!f||typeof f.desc.get!=='function')return;const og=f.desc.get;\n" +
      "  try{const g=Object.getOwnPropertyDescriptor({get [prop](){try{return fn(og.call(this),this);}catch(e){cleanErr(e,(new G.Error()).stack);throw e;}}},prop).get;if(origToStr)nativeMap.set(g,origToStr.call(og));Object.defineProperty(f.owner,prop,{get:g,set:f.desc.set,enumerable:f.desc.enumerable,configurable:f.desc.configurable});}catch(_){}\n" +
      "}\n" +
      "if(G.navigator){\n" +
      "  const np=Object.getPrototypeOf(G.navigator);\n" +
      "  if(fp.userAgent&&G.navigator.userAgent!==fp.userAgent)wrapGetter(np,'userAgent',()=>fp.userAgent);\n" +
      "  if(fp.userAgent&&!isFirefoxUa){const av=fp.userAgent.replace(/^Mozilla\\//,'');if(G.navigator.appVersion!==av)wrapGetter(np,'appVersion',()=>av);}\n" +
      "  if(fp.platform&&G.navigator.platform!==fp.platform)wrapGetter(np,'platform',()=>fp.platform);\n" +
      "  if(fp.hardwareConcurrency>0&&G.navigator.hardwareConcurrency!==fp.hardwareConcurrency)wrapGetter(np,'hardwareConcurrency',()=>fp.hardwareConcurrency);\n" +
      "  if(G.navigator.webdriver!==false&&'webdriver' in G.navigator)wrapGetter(np,'webdriver',()=>false);\n" +
      "  if(Array.isArray(CFG.effectiveLanguages)&&CFG.effectiveLanguages.length>0){\n" +
      "    const fl=Object.freeze(CFG.effectiveLanguages.slice());\n" +
      "    if(G.navigator.language!==fl[0])wrapGetter(np,'language',()=>fl[0]);\n" +
      "    if(Array.isArray(G.navigator.languages)&&G.navigator.languages.join(',')!==fl.join(','))wrapGetter(np,'languages',()=>fl);\n" +
      "  }\n" +
      "}\n" +
      "const glCtxMap=new WeakMap();const glPresMap=new WeakMap();const rawReadMap=new WeakMap();\n" +
      "const patchGl=(proto)=>{\n" +
      "  if(!proto)return;\n" +
      "  const origRP=proto.readPixels;\n" +
      "  if(typeof origRP==='function')rawReadMap.set(proto,origRP);\n" +
      "  if(fp.webglImageMode==='NOISE'){\n" +
      "    wrapMethod(proto,'getContextAttributes',function(orig,args){const a=orig.apply(this,args);if(a&&glPresMap.has(this))a.preserveDrawingBuffer=glPresMap.get(this);return a;});\n" +
      "    wrapMethod(proto,'readPixels',function(orig,args){\n" +
      "      const r=orig.apply(this,args);\n" +
      "      try{const w=args[2]||0,h=args[3]||0,fmt=args[4],typ=args[5],px=args[6];\n" +
      "      if(px&&(px instanceof Uint8Array)&&w>=32&&h>=16&&fmt===this.RGBA&&typ===this.UNSIGNED_BYTE){perturb(px,w,h,0x9eb9100,true);}}catch(_){}\n" +
      "      return r;\n" +
      "    });\n" +
      "  }\n" +
      "  if(fp.webglMetadataMode==='CUSTOM'&&!isFirefoxUa){\n" +
      "    wrapMethod(proto,'getParameter',function(orig,args){\n" +
      "      const p=args[0],res=orig.apply(this,args);\n" +
      "      if(p===0x1f00)return 'WebKit';if(p===0x1f01)return 'WebKit WebGL';\n" +
      "      if(p===0x9245&&fp.webglVendor&&res!==fp.webglVendor)return fp.webglVendor;\n" +
      "      if(p===0x9246&&fp.webglRenderer&&res!==fp.webglRenderer)return fp.webglRenderer;\n" +
      "      return res;\n" +
      "    });\n" +
      "  }\n" +
      "};\n" +
      "if(G.WebGLRenderingContext)patchGl(G.WebGLRenderingContext.prototype);\n" +
      "if(G.WebGL2RenderingContext)patchGl(G.WebGL2RenderingContext.prototype);\n" +
      "if(G.OffscreenCanvas&&G.OffscreenCanvas.prototype){\n" +
      "  const ocProto=G.OffscreenCanvas.prototype;\n" +
      "  const oc2dProto=G.OffscreenCanvasRenderingContext2D&&G.OffscreenCanvasRenderingContext2D.prototype;\n" +
      "  const origGetImg=oc2dProto?oc2dProto.getImageData:null;\n" +
      "  const ctx2dMap=new WeakMap();\n" +
      "  wrapMethod(ocProto,'getContext',function(orig,args){\n" +
      "    const t=String(args[0]||'').toLowerCase();\n" +
      "    if(t==='2d'){const c=orig.apply(this,args);if(c)ctx2dMap.set(this,c);return c;}\n" +
      "    if(fp.webglImageMode==='NOISE'&&(t==='webgl'||t==='webgl2'||t==='experimental-webgl')){\n" +
      "      const uo=args[1]&&typeof args[1]==='object'?args[1]:null;\n" +
      "      const up=Boolean(uo&&uo.preserveDrawingBuffer);\n" +
      "      const gl=orig.call(this,args[0],Object.assign({},uo||{},{preserveDrawingBuffer:true}));\n" +
      "      if(gl){glCtxMap.set(this,gl);glPresMap.set(gl,up);}\n" +
      "      return gl;\n" +
      "    }\n" +
      "    return orig.apply(this,args);\n" +
      "  });\n" +
      "  const buildClone=(src)=>{\n" +
      "    const w=src.width,h=src.height;if(w<32||h<16||w*h>2000000)return null;\n" +
      "    const c2d=ctx2dMap.get(src);\n" +
      "    if(c2d&&origGetImg&&fp.canvasMode==='NOISE'){\n" +
      "      const img=origGetImg.call(c2d,0,0,w,h);if(!perturb(img.data,w,h,0xca11ba5,false))return null;\n" +
      "      const cl=new G.OffscreenCanvas(w,h);const cc=cl.getContext('2d');if(!cc)return null;cc.putImageData(img,0,0);return cl;\n" +
      "    }\n" +
      "    const gl=glCtxMap.get(src);\n" +
      "    if(gl&&fp.webglImageMode==='NOISE'){\n" +
      "      const rawRP=rawReadMap.get(Object.getPrototypeOf(gl))||gl.readPixels;\n" +
      "      const px=new Uint8Array(w*h*4);rawRP.call(gl,0,0,w,h,gl.RGBA,gl.UNSIGNED_BYTE,px);\n" +
      "      const fl=new Uint8ClampedArray(w*h*4);const rb=w*4;\n" +
      "      for(let y=0;y<h;y++){fl.set(px.subarray((h-1-y)*rb,(h-y)*rb),y*rb);}\n" +
      "      if(!perturb(fl,w,h,0x9eb9100,false))return null;\n" +
      "      const cl=new G.OffscreenCanvas(w,h);const cc=cl.getContext('2d');if(!cc)return null;cc.putImageData(new G.ImageData(fl,w,h),0,0);return cl;\n" +
      "    }\n" +
      "    return null;\n" +
      "  };\n" +
      "  if(fp.canvasMode==='NOISE'||fp.canvasMode==='BLOCK'||fp.webglImageMode==='NOISE'){\n" +
      "    wrapMethod(ocProto,'convertToBlob',function(orig,args){\n" +
      "      if(fp.canvasMode==='BLOCK'&&ctx2dMap.has(this))return Promise.resolve(new G.Blob([],{type:(args[0]&&args[0].type)||'image/png'}));\n" +
      "      try{const cl=buildClone(this);if(cl)return orig.apply(cl,args);}catch(_){}\n" +
      "      return orig.apply(this,args);\n" +
      "    });\n" +
      "    if(fp.canvasMode==='NOISE'||fp.canvasMode==='BLOCK'){\n" +
      "      if(oc2dProto){\n" +
      "        wrapMethod(oc2dProto,'getImageData',function(orig,args){\n" +
      "          const img=orig.apply(this,args);\n" +
      "          if(fp.canvasMode==='BLOCK'){img.data.fill(0);return img;}\n" +
      "          try{perturb(img.data,img.width||0,img.height||0,0xca11ba5,false);}catch(_){}\n" +
      "          return img;\n" +
      "        });\n" +
      "      }\n" +
      "      wrapMethod(ocProto,'transferToImageBitmap',function(orig,args){\n" +
      "        try{const cl=buildClone(this);if(cl){const bmp=orig.call(cl);const c2d=ctx2dMap.get(this);if(c2d)c2d.clearRect(0,0,this.width,this.height);return bmp;}}catch(_){}\n" +
      "        return orig.apply(this,args);\n" +
      "      });\n" +
      "    }\n" +
      "  }\n" +
      "}\n" +
      "if(G.Intl&&G.Intl.DateTimeFormat){\n" +
      "  const tTz=CFG.effectiveTimezone||'';\n" +
      "  const tLoc=Array.isArray(CFG.effectiveLanguages)&&CFG.effectiveLanguages.length>0?CFG.effectiveLanguages[0]:'';\n" +
      "  try{\n" +
      "    const oDTF=G.Intl.DateTimeFormat;const res=new oDTF().resolvedOptions();\n" +
      "    const nTz=Boolean(tTz&&res.timeZone!==tTz);\n" +
      "    const nLoc=Boolean(tLoc&&res.locale.toLowerCase()!==tLoc.toLowerCase());\n" +
      "    if(nTz){\n" +
      "      const getOff=(dt)=>{try{const ps=new oDTF('en-US',{timeZone:tTz,timeZoneName:'shortOffset'}).formatToParts(dt);const tp=ps.find(x=>x.type==='timeZoneName');if(tp&&tp.value){if(tp.value==='GMT'||tp.value==='UTC')return 0;const m=/GMT([+-])(\\d{1,2})(?::?(\\d{2}))?/.exec(tp.value);if(m)return(m[1]==='+'?-1:1)*(parseInt(m[2],10)*60+parseInt(m[3]||'0',10));}}catch(_){}return null;};\n" +
      "      if(getOff(new G.Date())!==null)wrapMethod(G.Date.prototype,'getTimezoneOffset',function(orig,args){const r=orig.apply(this,args);const o=getOff(this);return o!==null?o:r;});\n" +
      "    }\n" +
      "    if(nTz||nLoc){\n" +
      "      const pDTF=function DateTimeFormat(l,o){const loc=(l===undefined||l===null)&&nLoc?tLoc:l;const opts=o?Object.assign({},o):{};if(nTz&&!opts.timeZone)opts.timeZone=tTz;return new.target?Reflect.construct(oDTF,[loc,opts],new.target):oDTF.call(this,loc,opts);};\n" +
      "      pDTF.prototype=oDTF.prototype;pDTF.supportedLocalesOf=oDTF.supportedLocalesOf;if(origToStr)nativeMap.set(pDTF,origToStr.call(oDTF));G.Intl.DateTimeFormat=pDTF;\n" +
      "      wrapMethod(oDTF.prototype,'resolvedOptions',function(orig,args){const o=orig.apply(this,args);if(nTz&&(!o.timeZone||o.timeZone===res.timeZone))o.timeZone=tTz;if(nLoc&&(!o.locale||o.locale===res.locale))o.locale=tLoc;return o;});\n" +
      "    }\n" +
      "  }catch(_){}\n" +
      "}\n" +
      "}catch(_){}\n" +
      "})(" + cfgJson + ");\n"
    );
  }

  // Shared cross-realm registries discovered across same-origin iframes via private closure handshake
  // (zero own properties or symbols added to any window or document!)
  let sharedRegistry = null;
  if (typeof HANDSHAKE === "string" && HANDSHAKE.length >= 16) {
    const ancestorCandidates = [];
    try {
      let cur = window;
      for (let depth = 0; depth < 12; depth++) {
        const parentWin = cur.parent;
        if (!parentWin || parentWin === cur) break;
        ancestorCandidates.push(parentWin);
        cur = parentWin;
      }
    } catch (_) {}
    try {
      if (window.opener && window.opener !== window) {
        ancestorCandidates.push(window.opener);
      }
    } catch (_) {}
    for (let i = 0; i < ancestorCandidates.length; i++) {
      try {
        const fts =
          ancestorCandidates[i] &&
          ancestorCandidates[i].Function &&
          ancestorCandidates[i].Function.prototype &&
          ancestorCandidates[i].Function.prototype.toString;
        if (typeof fts === "function") {
          const reg = fts.call(null, HANDSHAKE);
          if (reg && reg.nativeStringMap && typeof reg.nativeStringMap.has === "function") {
            sharedRegistry = reg;
            break;
          }
        }
      } catch (_) {}
    }
  }
  if (!sharedRegistry) {
    sharedRegistry = {
      hookedRealms: new WeakSet(),
      nativeStringMap: new WeakMap()
    };
  }
  const hookedRealms = sharedRegistry.hookedRealms;
  const nativeStringMap = sharedRegistry.nativeStringMap;
  const webglContextMap = new WeakMap();
  const webglPreservePref = new WeakMap();
  const rawReadPixelsMap = new WeakMap();
  const offscreen2dMap = new WeakMap();
  const offscreenWebglMap = new WeakMap();
  const taggedRectMeta = new WeakMap();
  const renderedAudioBuffers = new WeakSet();
  const perturbedAudioChannels = new WeakMap();
  const mediaDeviceOverrideMap = new WeakMap();
  const protectedBlobUrls = new Set();

  const rectRng = makeRng(0x7ec7a01);
  const rectDw = (rectRng() - 0.5) * 1e-5;
  const rectDh = (rectRng() - 0.5) * 1e-5;
  let cachedWorkerPrelude = null;

  // Strips internal wrapper frames from SpiderMonkey Error.stack & aligns fileName/lineNumber/columnNumber
  // to the caller frame so illegal-invocation errors match native C++ errors bit-for-bit.
  function cleanErrorForCaller(err, refStackStr) {
    if (!err || (typeof err !== "object" && typeof err !== "function")) return;
    try {
      if (typeof refStackStr !== "string") return;
      const hasTrail = refStackStr.endsWith("\n");
      const refFrames = refStackStr.split("\n").filter(Boolean);
      const callerFrames = refFrames.slice(1);
      const eFrames = String(err.stack || "").split("\n").filter(Boolean);

      let tailStart = eFrames.length;
      if (callerFrames.length > 0 && eFrames.length >= callerFrames.length) {
        let matched = true;
        const off = eFrames.length - callerFrames.length;
        for (let i = 0; i < callerFrames.length; i++) {
          if (eFrames[off + i] !== callerFrames[i]) {
            matched = false;
            break;
          }
        }
        if (matched) tailStart = off;
      }

      const refFileMatch = /@(.*):\d+:\d+$/.exec(refFrames[0] || "");
      const selfFile = refFileMatch ? refFileMatch[1] : null;
      const keptPrefix = [];
      for (let i = 0; i < tailStart; i++) {
        const fm = /@(.*):\d+:\d+$/.exec(eFrames[i]);
        if (selfFile && fm && fm[1] === selfFile) continue;
        keptPrefix.push(eFrames[i]);
      }

      const finalFrames = keptPrefix.concat(eFrames.slice(tailStart));
      const cleanStack = finalFrames.join("\n") + (hasTrail ? "\n" : "");
      try {
        err.stack = cleanStack;
      } catch (_) {
        try {
          Object.defineProperty(err, "stack", {
            value: cleanStack,
            writable: true,
            enumerable: false,
            configurable: true
          });
        } catch (_) {}
      }

      const topFrame = finalFrames[0] || "";
      const locMatch = /@(.*):(\d+):(\d+)$/.exec(topFrame);
      if (locMatch) {
        const meta = {
          fileName: locMatch[1],
          lineNumber: parseInt(locMatch[2], 10),
          columnNumber: parseInt(locMatch[3], 10)
        };
        const keys = Object.keys(meta);
        for (let i = 0; i < keys.length; i++) {
          const k = keys[i];
          if (k in err) {
            try {
              Object.defineProperty(err, k, {
                value: meta[k],
                writable: true,
                enumerable: false,
                configurable: true
              });
            } catch (_) {}
          }
        }
      }
    } catch (_) {}
  }

  function findOwnerWithDescriptor(obj, prop) {
    let cur = obj;
    while (cur) {
      const desc = Object.getOwnPropertyDescriptor(cur, prop);
      if (desc) return { owner: cur, desc };
      cur = Object.getPrototypeOf(cur);
    }
    return null;
  }

  function createTypedInstance(proto, propValues) {
    const obj = proto ? Object.create(proto) : {};
    const keys = Object.keys(propValues);
    for (let i = 0; i < keys.length; i++) {
      const k = keys[i];
      Object.defineProperty(obj, k, {
        value: propValues[k],
        writable: false,
        enumerable: true,
        configurable: true
      });
    }
    return obj;
  }

  // Patches a window realm (top window OR any synchronous about:blank / srcdoc / same-origin iframe window)
  function patchRealm(W) {
    if (!W || hookedRealms.has(W)) return;
    let WFnProto, WNav, WDoc, WScreen;
    try {
      WFnProto = W.Function && W.Function.prototype;
      WNav = W.navigator;
      WDoc = W.document;
      WScreen = W.screen;
      if (!WFnProto || !WNav) return;
    } catch (_) {
      // Cross-origin iframe -> SecurityError, ignore cleanly
      return;
    }
    hookedRealms.add(W);

    const origToString = WFnProto.toString;
    const patchedToString = ({
      toString() {
        if (HANDSHAKE && arguments.length === 1 && arguments[0] === HANDSHAKE) {
          return sharedRegistry;
        }
        if (typeof this === "function" && nativeStringMap.has(this)) {
          return nativeStringMap.get(this);
        }
        try {
          return origToString.call(this);
        } catch (e) {
          cleanErrorForCaller(e, (new W.Error()).stack);
          throw e;
        }
      }
    }).toString;
    nativeStringMap.set(patchedToString, origToString.call(origToString));
    try {
      Object.defineProperty(WFnProto, "toString", {
        value: patchedToString,
        writable: true,
        enumerable: false,
        configurable: true
      });
    } catch (_) {}

    function wrapMethod(proto, prop, handler) {
      if (!proto) return;
      const origDesc = Object.getOwnPropertyDescriptor(proto, prop);
      if (!origDesc || typeof origDesc.value !== "function") return;
      const orig = origDesc.value;
      try {
        const wrapped = ({
          [prop]() {
            try {
              return handler.call(this, orig, arguments);
            } catch (e) {
              cleanErrorForCaller(e, (new W.Error()).stack);
              throw e;
            }
          }
        })[prop];
        if (wrapped.length !== orig.length) {
          Object.defineProperty(wrapped, "length", {
            value: orig.length,
            writable: false,
            enumerable: false,
            configurable: true
          });
        }
        nativeStringMap.set(wrapped, origToString.call(orig));
        Object.defineProperty(proto, prop, {
          value: wrapped,
          writable: origDesc.writable,
          enumerable: origDesc.enumerable,
          configurable: origDesc.configurable
        });
      } catch (_) {}
    }

    function wrapGetter(proto, prop, computeValue) {
      if (!proto) return;
      const found = findOwnerWithDescriptor(proto, prop);
      if (found && typeof found.desc.get === "function") {
        const origGet = found.desc.get;
        try {
          const getter = Object.getOwnPropertyDescriptor({
            get [prop]() {
              try {
                const realVal = origGet.call(this);
                return computeValue(realVal, this);
              } catch (e) {
                cleanErrorForCaller(e, (new W.Error()).stack);
                throw e;
              }
            }
          }, prop).get;
          nativeStringMap.set(getter, origToString.call(origGet));
          Object.defineProperty(found.owner, prop, {
            get: getter,
            set: found.desc.set,
            enumerable: found.desc.enumerable,
            configurable: found.desc.configurable
          });
        } catch (_) {}
      } else if (!found) {
        try {
          const getter = Object.getOwnPropertyDescriptor({
            get [prop]() {
              if (this !== WNav && !(this instanceof W.Navigator)) {
                const err = new W.TypeError("'" + prop + "' called on an object that does not implement interface Navigator.");
                cleanErrorForCaller(err, (new W.Error()).stack);
                throw err;
              }
              return computeValue(undefined, this);
            }
          }, prop).get;
          nativeStringMap.set(getter, "function get " + prop + "() {\n    [native code]\n}");
          Object.defineProperty(proto, prop, {
            get: getter,
            enumerable: true,
            configurable: true
          });
        } catch (_) {}
      }
    }

    function wrapSetter(proto, prop, afterSet) {
      if (!proto) return;
      const found = findOwnerWithDescriptor(proto, prop);
      if (!found || typeof found.desc.set !== "function") return;
      const origSet = found.desc.set;
      try {
        const setter = Object.getOwnPropertyDescriptor({
          set [prop](val) {
            try {
              const ret = origSet.call(this, val);
              afterSet.call(this, val);
              return ret;
            } catch (e) {
              cleanErrorForCaller(e, (new W.Error()).stack);
              throw e;
            }
          }
        }, prop).set;
        nativeStringMap.set(setter, origToString.call(origSet));
        Object.defineProperty(found.owner, prop, {
          get: found.desc.get,
          set: setter,
          enumerable: found.desc.enumerable,
          configurable: found.desc.configurable
        });
      } catch (_) {}
    }

    function makeNativeMethod(name, length, fn) {
      const wrapped = ({
        [name]() {
          try {
            return fn.apply(this, arguments);
          } catch (e) {
            cleanErrorForCaller(e, (new W.Error()).stack);
            throw e;
          }
        }
      })[name];
      try {
        if (wrapped.length !== length) {
          Object.defineProperty(wrapped, "length", {
            value: length,
            writable: false,
            enumerable: false,
            configurable: true
          });
        }
        nativeStringMap.set(wrapped, "function " + name + "() {\n    [native code]\n}");
      } catch (_) {}
      return wrapped;
    }

    // 0. Comprehensive Synchronous Iframe Shield
    // Defeats appendChild / insertBefore / replaceChild / append / prepend / after / before / replaceWith /
    // insertAdjacentHTML / innerHTML / outerHTML / document.write + window[0] iframe bypasses!
    if (W.HTMLIFrameElement && W.HTMLIFrameElement.prototype) {
      const iframeProto = W.HTMLIFrameElement.prototype;
      const origContentWinDesc = Object.getOwnPropertyDescriptor(iframeProto, "contentWindow");
      const origContentWinGet = origContentWinDesc && origContentWinDesc.get;

      const patchSingleIframe = (node) => {
        if (!origContentWinGet || !node) return;
        try {
          const cw = origContentWinGet.call(node);
          if (cw) patchRealm(cw);
        } catch (_) {}
      };

      const patchSubtreeIframes = (node) => {
        if (!node || !origContentWinGet) return;
        try {
          if (node.nodeType === 1 && node.tagName === "IFRAME") {
            patchSingleIframe(node);
            return;
          }
          if (typeof node.querySelectorAll === "function") {
            const frames = node.querySelectorAll("iframe");
            for (let i = 0; i < frames.length; i++) {
              patchSingleIframe(frames[i]);
            }
          }
        } catch (_) {}
      };

      const collectPendingIframes = (node) => {
        if (!node || typeof node !== "object") return null;
        try {
          if (node.nodeType === 1 && node.tagName === "IFRAME") {
            return [node];
          }
          if (typeof node.querySelectorAll === "function") {
            const frames = node.querySelectorAll("iframe");
            if (frames && frames.length > 0) {
              return Array.prototype.slice.call(frames);
            }
          }
        } catch (_) {}
        return null;
      };

      const patchIframeList = (list) => {
        if (!list) return;
        for (let i = 0; i < list.length; i++) {
          patchSingleIframe(list[i]);
        }
      };

      wrapGetter(iframeProto, "contentWindow", (realWin) => {
        if (realWin) patchRealm(realWin);
        return realWin;
      });
      wrapGetter(iframeProto, "contentDocument", (realDoc) => {
        try {
          if (realDoc && realDoc.defaultView) patchRealm(realDoc.defaultView);
        } catch (_) {}
        return realDoc;
      });

      if (W.Node && W.Node.prototype && origContentWinGet) {
        ["appendChild", "insertBefore", "replaceChild"].forEach((m) => {
          wrapMethod(W.Node.prototype, m, function (orig, args) {
            // Snapshot iframes BEFORE orig.apply empties any DocumentFragment (defeats CreepJS PHANTOM_DARKNESS!)
            const pending = collectPendingIframes(args[0]);
            const ret = orig.apply(this, args);
            if (pending) {
              patchIframeList(pending);
            } else {
              patchSubtreeIframes(args[0]);
            }
            return ret;
          });
        });
      }

      if (W.Element && W.Element.prototype && origContentWinGet) {
        const elProto = W.Element.prototype;
        ["append", "prepend", "after", "before", "replaceWith"].forEach((m) => {
          wrapMethod(elProto, m, function (orig, args) {
            const pendingAll = [];
            for (let i = 0; i < args.length; i++) {
              const p = collectPendingIframes(args[i]);
              if (p) {
                for (let j = 0; j < p.length; j++) pendingAll.push(p[j]);
              }
            }
            const ret = orig.apply(this, args);
            if (pendingAll.length > 0) {
              patchIframeList(pendingAll);
            }
            return ret;
          });
        });
        wrapMethod(elProto, "insertAdjacentElement", function (orig, args) {
          const pending = collectPendingIframes(args[1]);
          const ret = orig.apply(this, args);
          if (pending) {
            patchIframeList(pending);
          } else {
            patchSubtreeIframes(args[1]);
          }
          return ret;
        });
        wrapMethod(elProto, "insertAdjacentHTML", function (orig, args) {
          const ret = orig.apply(this, args);
          patchSubtreeIframes(this.parentNode || this);
          return ret;
        });
        wrapSetter(elProto, "innerHTML", function () {
          patchSubtreeIframes(this);
        });
        wrapSetter(elProto, "outerHTML", function () {
          patchSubtreeIframes(this.parentNode || WDoc);
        });
      }

      if (W.Document && W.Document.prototype && origContentWinGet) {
        ["write", "writeln"].forEach((m) => {
          wrapMethod(W.Document.prototype, m, function (orig, args) {
            const ret = orig.apply(this, args);
            patchSubtreeIframes(this);
            return ret;
          });
        });
      }
    }

    // 0b. CSP-Safe Web Worker & SharedWorker Shield
    // On native Firefox/GeckoView 153, C++ engine prefs + FPP propagate UA, appVersion, platform, hardware,
    // languages, TZ, Canvas, and WebGL uniformly across URL Worker, Blob Worker, SharedWorker, AND ServiceWorker!
    // Only wrap Worker/SharedWorker when JS Canvas blocking or non-Firefox spoofing is active.
    const skipWorkerWrap = isFirefoxUa && !useJsCanvasBlock;
    if (!skipWorkerWrap && W.URL && typeof W.URL.revokeObjectURL === "function") {
      wrapMethod(W.URL, "revokeObjectURL", function (orig, args) {
        const u = String(args[0] || "");
        if (u && protectedBlobUrls.has(u)) {
          W.setTimeout(() => {
            protectedBlobUrls.delete(u);
            try { orig.call(this, u); } catch (_) {}
          }, 5000);
          return;
        }
        return orig.apply(this, args);
      });
    }

    function wrapWorkerCtor(ctorName) {
      if (skipWorkerWrap) return;
      const OrigCtor = W[ctorName];
      if (typeof OrigCtor !== "function") return;
      const WrappedCtor = function (scriptURL, options) {
        if (!new.target) {
          try {
            return OrigCtor.apply(this, arguments);
          } catch (e) {
            cleanErrorForCaller(e, (new W.Error()).stack);
            throw e;
          }
        }
        try {
          const rawStr = String(scriptURL);
          const baseHref = W.location && W.location.href ? W.location.href : undefined;
          const absUrlObj = new W.URL(rawStr, baseHref);
          const absUrl = absUrlObj.href;
          const isBlob = absUrl.indexOf("blob:") === 0;
          const isSameOriginHttp =
            (absUrlObj.protocol === "http:" || absUrlObj.protocol === "https:") &&
            W.location &&
            absUrlObj.origin === W.location.origin;
          if (!isBlob && !isSameOriginHttp) {
            return Reflect.construct(OrigCtor, arguments, new.target);
          }
          if (isBlob) {
            protectedBlobUrls.add(absUrl);
            W.setTimeout(() => protectedBlobUrls.delete(absUrl), 10000);
          }
          if (!cachedWorkerPrelude) {
            cachedWorkerPrelude = buildWorkerPrelude(CFG);
          }
          const isModule = options && typeof options === "object" && options.type === "module";
          const bootstrap = isModule
            ? cachedWorkerPrelude + "\nawait import(" + JSON.stringify(absUrl) + ");\n"
            : cachedWorkerPrelude + "\nimportScripts(" + JSON.stringify(absUrl) + ");\n";
          const wrapperBlob = new W.Blob([bootstrap], { type: "application/javascript" });
          const wrapperUrl = W.URL.createObjectURL(wrapperBlob);
          W.setTimeout(() => {
            try { W.URL.revokeObjectURL(wrapperUrl); } catch (_) {}
          }, 30000);
          const fwdArgs = options !== undefined ? [wrapperUrl, options] : [wrapperUrl];
          return Reflect.construct(OrigCtor, fwdArgs, new.target);
        } catch (_) {
          try {
            return Reflect.construct(OrigCtor, arguments, new.target);
          } catch (e2) {
            cleanErrorForCaller(e2, (new W.Error()).stack);
            throw e2;
          }
        }
      };
      try {
        Object.defineProperty(WrappedCtor, "name", { value: ctorName, configurable: true });
        Object.defineProperty(WrappedCtor, "length", { value: OrigCtor.length, configurable: true });
        WrappedCtor.prototype = OrigCtor.prototype;
        nativeStringMap.set(WrappedCtor, origToString.call(OrigCtor));
        Object.defineProperty(W, ctorName, {
          value: WrappedCtor,
          writable: true,
          enumerable: false,
          configurable: true
        });
      } catch (_) {}
    }
    wrapWorkerCtor("Worker");
    wrapWorkerCtor("SharedWorker");

    // 1. Navigator identity & hardware (ONLY hook when Gecko C++ does not already return the target value!)
    const navProto = Object.getPrototypeOf(WNav) || (W.Navigator && W.Navigator.prototype);
    if (fp.userAgent && WNav.userAgent !== fp.userAgent) {
      wrapGetter(navProto, "userAgent", () => fp.userAgent);
    }
    if (fp.userAgent && !isFirefoxUa) {
      const targetAppVer = fp.userAgent.replace(/^Mozilla\//, "");
      if (WNav.appVersion !== targetAppVer) {
        wrapGetter(navProto, "appVersion", () => targetAppVer);
      }
      if (WNav.oscpu !== undefined) wrapGetter(navProto, "oscpu", () => undefined);
      if (WNav.buildID !== undefined) wrapGetter(navProto, "buildID", () => undefined);
      if (WNav.productSub !== "20030107") wrapGetter(navProto, "productSub", () => "20030107");
    }
    if (fp.platform && WNav.platform !== fp.platform) {
      wrapGetter(navProto, "platform", () => fp.platform);
    }
    if (fp.vendor !== undefined && WNav.vendor !== fp.vendor) {
      wrapGetter(navProto, "vendor", () => fp.vendor);
    }
    if (fp.hardwareConcurrency > 0 && WNav.hardwareConcurrency !== fp.hardwareConcurrency) {
      wrapGetter(navProto, "hardwareConcurrency", () => fp.hardwareConcurrency);
    }
    if (!isFirefoxUa && fp.deviceMemoryGb > 0 && WNav.deviceMemory !== fp.deviceMemoryGb) {
      wrapGetter(navProto, "deviceMemory", () => fp.deviceMemoryGb);
    }
    if (fp.maxTouchPoints > 0 && WNav.maxTouchPoints !== fp.maxTouchPoints) {
      wrapGetter(navProto, "maxTouchPoints", () => fp.maxTouchPoints);
    }
    if (WNav.webdriver !== false) {
      wrapGetter(navProto, "webdriver", () => false);
    }
    const desiredDnt = fp.doNotTrack ? "1" : "unspecified";
    if (fp.doNotTrack && WNav.doNotTrack !== "1") {
      wrapGetter(navProto, "doNotTrack", () => "1");
    } else if (!fp.doNotTrack && WNav.doNotTrack === "1") {
      wrapGetter(navProto, "doNotTrack", () => desiredDnt);
    }

    if (Array.isArray(CFG.effectiveLanguages) && CFG.effectiveLanguages.length > 0) {
      const frozenLangs = Object.freeze(CFG.effectiveLanguages.slice());
      if (WNav.language !== frozenLangs[0]) {
        wrapGetter(navProto, "language", () => frozenLangs[0]);
      }
      const curLangsStr = Array.isArray(WNav.languages) ? WNav.languages.join(",") : "";
      if (curLangsStr !== frozenLangs.join(",")) {
        wrapGetter(navProto, "languages", () => frozenLangs);
      }
    }

    // Client Hints (never inject onto Firefox UA)
    if (!isFirefoxUa && fp.clientHintsEnabled && fp.chUaBrands) {
      const parsedBrands = [];
      const regex = /"([^"]+)"\s*;\s*v="([^"]+)"/g;
      let match;
      while ((match = regex.exec(fp.chUaBrands)) !== null) {
        parsedBrands.push({ brand: match[1], version: match[2] });
      }
      const fullVersionList = parsedBrands.map((b) => ({
        brand: b.brand,
        version: b.brand.indexOf("Brand") >= 0 ? (b.version + ".0.0.0") : (fp.chUaFullVersion || (b.version + ".0.0.0"))
      }));
      const uaDataObj = {
        brands: Object.freeze(parsedBrands),
        mobile: !!fp.chUaMobile,
        platform: fp.chUaPlatform || "Android",
        getHighEntropyValues: makeNativeMethod("getHighEntropyValues", 1, function (hints) {
          const all = {
            architecture: fp.chUaArch || "arm",
            bitness: fp.chUaBitness || "64",
            brands: parsedBrands,
            fullVersionList,
            mobile: !!fp.chUaMobile,
            model: fp.chUaModel || fp.deviceModel || "",
            platform: fp.chUaPlatform || "Android",
            platformVersion: fp.chUaPlatformVersion || "14.0.0",
            uaFullVersion: fp.chUaFullVersion || "131.0.0.0",
            wow64: false
          };
          const res = { brands: parsedBrands, mobile: !!fp.chUaMobile, platform: all.platform };
          if (Array.isArray(hints)) {
            for (const h of hints) {
              if (h in all) res[h] = all[h];
            }
          }
          return Promise.resolve(res);
        }),
        toJSON: makeNativeMethod("toJSON", 0, function () {
          return {
            brands: parsedBrands,
            mobile: !!fp.chUaMobile,
            platform: fp.chUaPlatform || "Android"
          };
        })
      };
      wrapGetter(navProto, "userAgentData", () => uaDataObj);
    }

    // 2. Screen, DPR & matchMedia CSS query alignment (only active when user disables followDeviceScreen)
    if (!fp.followDeviceScreen && WScreen && fp.screenWidth > 0 && fp.screenHeight > 0) {
      const scrProto = Object.getPrototypeOf(WScreen) || (W.Screen && W.Screen.prototype);
      const targetW = fp.screenWidth;
      const targetH = fp.screenHeight;
      const targetAvailH = Math.max(300, targetH - 24);
      const targetDpr = fp.devicePixelRatio > 0 ? fp.devicePixelRatio : W.devicePixelRatio;
      const cd = fp.colorDepth || 24;

      if (WScreen.width !== targetW) wrapGetter(scrProto, "width", () => targetW);
      if (WScreen.height !== targetH) wrapGetter(scrProto, "height", () => targetH);
      if (WScreen.availWidth !== targetW) wrapGetter(scrProto, "availWidth", () => targetW);
      if (WScreen.availHeight !== targetAvailH) wrapGetter(scrProto, "availHeight", () => targetAvailH);
      if (WScreen.colorDepth !== cd) wrapGetter(scrProto, "colorDepth", () => cd);
      if (WScreen.pixelDepth !== cd) wrapGetter(scrProto, "pixelDepth", () => cd);
      if (W.outerWidth !== targetW) wrapGetter(W, "outerWidth", () => targetW);
      if (W.outerHeight !== targetH) wrapGetter(W, "outerHeight", () => targetH);
      if (Math.abs(W.devicePixelRatio - targetDpr) > 0.01) {
        wrapGetter(W, "devicePixelRatio", () => targetDpr);
      }

      const evalMediaFeature = (part) => {
        const q = part.trim().toLowerCase().replace(/^\(+|\)+$/g, "").trim();
        let m = /^(min-|max-)?device-width\s*:\s*([0-9.]+)px$/.exec(q);
        if (m) {
          const val = parseFloat(m[2]);
          if (m[1] === "min-") return targetW >= val;
          if (m[1] === "max-") return targetW <= val;
          return Math.abs(targetW - val) < 0.5;
        }
        m = /^(min-|max-)?device-height\s*:\s*([0-9.]+)px$/.exec(q);
        if (m) {
          const val = parseFloat(m[2]);
          if (m[1] === "min-") return targetH >= val;
          if (m[1] === "max-") return targetH <= val;
          return Math.abs(targetH - val) < 0.5;
        }
        m = /^(min-|max-)?resolution\s*:\s*([0-9.]+)(dppx|x|dpi)$/.exec(q);
        if (m) {
          const val = m[3] === "dpi" ? parseFloat(m[2]) / 96 : parseFloat(m[2]);
          if (m[1] === "min-") return targetDpr >= val - 0.005;
          if (m[1] === "max-") return targetDpr <= val + 0.005;
          return Math.abs(targetDpr - val) < 0.01;
        }
        m = /^-webkit-(min-|max-)?device-pixel-ratio\s*:\s*([0-9.]+)$/.exec(q);
        if (m) {
          const val = parseFloat(m[2]);
          if (m[1] === "min-") return targetDpr >= val - 0.005;
          if (m[1] === "max-") return targetDpr <= val + 0.005;
          return Math.abs(targetDpr - val) < 0.01;
        }
        return null;
      };

      const evalSpoofedMedia = (query) => {
        if (typeof query !== "string") return null;
        const segments = query.split(/\band\b/i);
        let sawKnown = false;
        for (let i = 0; i < segments.length; i++) {
          const seg = segments[i].trim().toLowerCase();
          if (!seg || seg === "screen" || seg === "all" || seg === "only screen") continue;
          const r = evalMediaFeature(seg);
          if (r === null) return null;
          sawKnown = true;
          if (!r) return false;
        }
        return sawKnown ? true : null;
      };

      const mqlOverrideMap = new WeakMap();
      const mmTarget = findOwnerWithDescriptor(W, "matchMedia");
      if (mmTarget && W.MediaQueryList && W.MediaQueryList.prototype) {
        wrapMethod(mmTarget.owner, "matchMedia", function (orig, args) {
          const mql = orig.apply(this, args);
          const spoofed = evalSpoofedMedia(args[0]);
          if (spoofed !== null && mql) {
            mqlOverrideMap.set(mql, spoofed);
          }
          return mql;
        });
        wrapGetter(W.MediaQueryList.prototype, "matches", (realVal, self) => {
          return mqlOverrideMap.has(self) ? mqlOverrideMap.get(self) : realVal;
        });
      }
    }

    // 3. WebGL & WebGL2 (only hook in JS when not handled natively by Gecko C++ FPP!)
    const patchWebGlProto = (proto) => {
      if (!proto) return;
      if (typeof proto.readPixels === "function") {
        rawReadPixelsMap.set(proto, proto.readPixels);
      }
      if (useJsWebglNoise) {
        wrapMethod(proto, "getContextAttributes", function (orig, args) {
          const attrs = orig.apply(this, args);
          if (attrs && webglPreservePref.has(this)) {
            attrs.preserveDrawingBuffer = webglPreservePref.get(this);
          }
          return attrs;
        });

        wrapMethod(proto, "readPixels", function (orig, args) {
          const res = orig.apply(this, args);
          try {
            const width = args[2] || 0;
            const height = args[3] || 0;
            const format = args[4];
            const type = args[5];
            const pixels = args[6];
            if (
              pixels &&
              (pixels instanceof Uint8Array || pixels instanceof W.Uint8Array) &&
              width >= 32 &&
              height >= 16 &&
              format === this.RGBA &&
              type === this.UNSIGNED_BYTE
            ) {
              // Canonical bottom-up perturbation matching toDataURL/toBlob/OffscreenCanvas bit-for-bit!
              perturbComplexBuffer(pixels, width, height, 0x9eb9100, true);
            }
          } catch (_) {}
          return res;
        });
      }

      if (fp.webglMetadataMode === "CUSTOM" && !isFirefoxUa) {
        wrapMethod(proto, "getParameter", function (orig, args) {
          const param = args[0];
          const res = orig.apply(this, args);
          if (param === 0x1f00) return "WebKit";
          if (param === 0x1f01) return "WebKit WebGL";
          if (param === 0x9245 && fp.webglVendor && res !== fp.webglVendor) return fp.webglVendor;
          if (param === 0x9246 && fp.webglRenderer && res !== fp.webglRenderer) return fp.webglRenderer;
          return res;
        });
      }
    };
    if (useJsWebglNoise || (fp.webglMetadataMode === "CUSTOM" && !isFirefoxUa)) {
      if (W.WebGLRenderingContext) patchWebGlProto(W.WebGLRenderingContext.prototype);
      if (W.WebGL2RenderingContext) patchWebGlProto(W.WebGL2RenderingContext.prototype);
    }

    // 4. Deterministic Canvas 2D, WebGL Image & OffscreenCanvas (only when JS layer is needed)
    const WCanvasProto = W.HTMLCanvasElement && W.HTMLCanvasElement.prototype;
    const WCtx2dProto = W.CanvasRenderingContext2D && W.CanvasRenderingContext2D.prototype;
    const WOffscreen2dProto = W.OffscreenCanvasRenderingContext2D && W.OffscreenCanvasRenderingContext2D.prototype;
    const origOcGetImageData = WOffscreen2dProto ? WOffscreen2dProto.getImageData : null;

    if (WCanvasProto && useJsWebglNoise) {
      wrapMethod(WCanvasProto, "getContext", function (orig, args) {
        const ctxType = String(args[0] || "").toLowerCase();
        if (ctxType === "webgl" || ctxType === "webgl2" || ctxType === "experimental-webgl") {
          const userOpts = args[1] && typeof args[1] === "object" ? args[1] : null;
          const userPreserve = Boolean(userOpts && userOpts.preserveDrawingBuffer);
          const opts = Object.assign({}, userOpts || {}, { preserveDrawingBuffer: true });
          const gl = orig.call(this, args[0], opts);
          if (gl) {
            webglContextMap.set(this, gl);
            webglPreservePref.set(gl, userPreserve);
          }
          return gl;
        }
        return orig.apply(this, args);
      });
    }

    if (WCanvasProto && WCtx2dProto && (useJsCanvasNoise || useJsCanvasBlock || useJsWebglNoise)) {
      const origGetImageData = WCtx2dProto.getImageData;
      const origToDataURL = WCanvasProto.toDataURL;
      const origToBlob = WCanvasProto.toBlob;

      const buildNoisyCloneCanvas = (sourceCanvas) => {
        const w = sourceCanvas.width;
        const h = sourceCanvas.height;
        if (w < 32 || h < 16 || w * h > 2000000) return null;
        const ownerDoc = sourceCanvas.ownerDocument || WDoc || document;

        const ctx2d = sourceCanvas.getContext("2d");
        if (ctx2d && useJsCanvasNoise) {
          const img = origGetImageData.call(ctx2d, 0, 0, w, h);
          if (!perturbComplexBuffer(img.data, w, h, 0xca11ba5, false)) return null;
          const clone = ownerDoc.createElement("canvas");
          clone.width = w;
          clone.height = h;
          const cctx = clone.getContext("2d");
          if (!cctx) return null;
          cctx.putImageData(img, 0, 0);
          return clone;
        }

        const gl = webglContextMap.get(sourceCanvas);
        if (gl && useJsWebglNoise) {
          // Use raw unhooked readPixels so we NEVER double-perturb!
          const rawRead = rawReadPixelsMap.get(Object.getPrototypeOf(gl)) || gl.readPixels;
          const pixels = new Uint8Array(w * h * 4);
          rawRead.call(gl, 0, 0, w, h, gl.RGBA, gl.UNSIGNED_BYTE, pixels);
          const flipped = new Uint8ClampedArray(w * h * 4);
          const rowBytes = w * 4;
          for (let y = 0; y < h; y++) {
            const srcOff = (h - 1 - y) * rowBytes;
            flipped.set(pixels.subarray(srcOff, srcOff + rowBytes), y * rowBytes);
          }
          if (!perturbComplexBuffer(flipped, w, h, 0x9eb9100, false)) return null;
          const clone = ownerDoc.createElement("canvas");
          clone.width = w;
          clone.height = h;
          const cctx = clone.getContext("2d");
          if (!cctx) return null;
          const ImgDataCtor = W.ImageData || ImageData;
          cctx.putImageData(new ImgDataCtor(flipped, w, h), 0, 0);
          return clone;
        }

        return null;
      };

      wrapMethod(WCanvasProto, "toDataURL", function (orig, args) {
        if (!this || typeof this.getContext !== "function" || typeof this.width !== "number") {
          return orig.apply(this, args);
        }
        if (useJsCanvasBlock) return "data:,";
        try {
          const clone = buildNoisyCloneCanvas(this);
          if (clone) return origToDataURL.apply(clone, args);
        } catch (_) {}
        return orig.apply(this, args);
      });

      wrapMethod(WCanvasProto, "toBlob", function (orig, args) {
        if (!this || typeof this.getContext !== "function" || typeof this.width !== "number") {
          return orig.apply(this, args);
        }
        if (useJsCanvasBlock) {
          if (typeof args[0] === "function") args[0](null);
          return;
        }
        try {
          const clone = buildNoisyCloneCanvas(this);
          if (clone) return origToBlob.apply(clone, args);
        } catch (_) {}
        return orig.apply(this, args);
      });

      if (useJsCanvasNoise || useJsCanvasBlock) {
        wrapMethod(WCtx2dProto, "getImageData", function (orig, args) {
          const img = orig.apply(this, args);
          if (useJsCanvasBlock) {
            img.data.fill(0);
            return img;
          }
          try {
            perturbComplexBuffer(img.data, img.width || 0, img.height || 0, 0xca11ba5, false);
          } catch (_) {}
          return img;
        });
      }
    }

    // 4b. Main-thread OffscreenCanvas alignment (only when JS layer is active)
    if (W.OffscreenCanvas && W.OffscreenCanvas.prototype && (useJsCanvasNoise || useJsCanvasBlock || useJsWebglNoise)) {
      const ocProto = W.OffscreenCanvas.prototype;
      const oc2dProto = WOffscreen2dProto;

      wrapMethod(ocProto, "getContext", function (orig, args) {
        const t = String(args[0] || "").toLowerCase();
        if (t === "2d") {
          const c2d = orig.apply(this, args);
          if (c2d) offscreen2dMap.set(this, c2d);
          return c2d;
        }
        if (useJsWebglNoise && (t === "webgl" || t === "webgl2" || t === "experimental-webgl")) {
          const userOpts = args[1] && typeof args[1] === "object" ? args[1] : null;
          const userPreserve = Boolean(userOpts && userOpts.preserveDrawingBuffer);
          const gl = orig.call(this, args[0], Object.assign({}, userOpts || {}, { preserveDrawingBuffer: true }));
          if (gl) {
            offscreenWebglMap.set(this, gl);
            webglPreservePref.set(gl, userPreserve);
          }
          return gl;
        }
        return orig.apply(this, args);
      });

      const buildNoisyOffscreenClone = (src) => {
        const w = src.width;
        const h = src.height;
        if (w < 32 || h < 16 || w * h > 2000000) return null;

        const c2d = offscreen2dMap.get(src);
        if (c2d && origOcGetImageData && useJsCanvasNoise) {
          const img = origOcGetImageData.call(c2d, 0, 0, w, h);
          if (!perturbComplexBuffer(img.data, w, h, 0xca11ba5, false)) return null;
          const clone = new W.OffscreenCanvas(w, h);
          const cctx = clone.getContext("2d");
          if (!cctx) return null;
          cctx.putImageData(img, 0, 0);
          return clone;
        }

        const gl = offscreenWebglMap.get(src);
        if (gl && useJsWebglNoise) {
          const rawRead = rawReadPixelsMap.get(Object.getPrototypeOf(gl)) || gl.readPixels;
          const pixels = new Uint8Array(w * h * 4);
          rawRead.call(gl, 0, 0, w, h, gl.RGBA, gl.UNSIGNED_BYTE, pixels);
          const flipped = new Uint8ClampedArray(w * h * 4);
          const rowBytes = w * 4;
          for (let y = 0; y < h; y++) {
            const srcOff = (h - 1 - y) * rowBytes;
            flipped.set(pixels.subarray(srcOff, srcOff + rowBytes), y * rowBytes);
          }
          if (!perturbComplexBuffer(flipped, w, h, 0x9eb9100, false)) return null;
          const clone = new W.OffscreenCanvas(w, h);
          const cctx = clone.getContext("2d");
          if (!cctx) return null;
          const ImgDataCtor = W.ImageData || ImageData;
          cctx.putImageData(new ImgDataCtor(flipped, w, h), 0, 0);
          return clone;
        }

        return null;
      };

      wrapMethod(ocProto, "convertToBlob", function (orig, args) {
        if (useJsCanvasBlock && offscreen2dMap.has(this)) {
          return Promise.resolve(new W.Blob([], { type: (args[0] && args[0].type) || "image/png" }));
        }
        try {
          const clone = buildNoisyOffscreenClone(this);
          if (clone) return orig.apply(clone, args);
        } catch (_) {}
        return orig.apply(this, args);
      });

      if (useJsCanvasNoise || useJsCanvasBlock) {
        if (oc2dProto) {
          wrapMethod(oc2dProto, "getImageData", function (orig, args) {
            const img = orig.apply(this, args);
            if (useJsCanvasBlock) {
              img.data.fill(0);
              return img;
            }
            try {
              perturbComplexBuffer(img.data, img.width || 0, img.height || 0, 0xca11ba5, false);
            } catch (_) {}
            return img;
          });
        }
        wrapMethod(ocProto, "transferToImageBitmap", function (orig, args) {
          try {
            const clone = buildNoisyOffscreenClone(this);
            if (clone) {
              const bmp = orig.call(clone);
              const c2d = offscreen2dMap.get(this);
              if (c2d) c2d.clearRect(0, 0, this.width, this.height);
              return bmp;
            }
          } catch (_) {}
          return orig.apply(this, args);
        });
      }
    }

    // 5. AudioContext Fingerprint (only perturbs OfflineAudioContext rendered buffers; stays 100% consistent
    // between getChannelData() and copyFromChannel(), and NEVER corrupts synthetic AudioBuffer trap probes!)
    if (fp.audioMode === "NOISE") {
      if (W.OfflineAudioContext && W.OfflineAudioContext.prototype) {
        const oacProto = W.OfflineAudioContext.prototype;
        wrapMethod(oacProto, "startRendering", function (orig, args) {
          const ret = orig.apply(this, args);
          if (ret && typeof ret.then === "function") {
            return ret.then((rendered) => {
              if (rendered) renderedAudioBuffers.add(rendered);
              return rendered;
            });
          }
          return ret;
        });
        const onCompleteDesc = Object.getOwnPropertyDescriptor(oacProto, "oncomplete");
        if (onCompleteDesc && typeof onCompleteDesc.set === "function") {
          const origOnCompleteSet = onCompleteDesc.set;
          const patchedOnCompleteSet = Object.getOwnPropertyDescriptor({
            set oncomplete(fn) {
              try {
                if (typeof fn !== "function") return origOnCompleteSet.call(this, fn);
                return origOnCompleteSet.call(this, function (ev) {
                  if (ev && ev.renderedBuffer) renderedAudioBuffers.add(ev.renderedBuffer);
                  return fn.call(this, ev);
                });
              } catch (e) {
                cleanErrorForCaller(e, (new W.Error()).stack);
                throw e;
              }
            }
          }, "oncomplete").set;
          nativeStringMap.set(patchedOnCompleteSet, origToString.call(origOnCompleteSet));
          try {
            Object.defineProperty(oacProto, "oncomplete", {
              get: onCompleteDesc.get,
              set: patchedOnCompleteSet,
              enumerable: onCompleteDesc.enumerable,
              configurable: onCompleteDesc.configurable
            });
          } catch (_) {}
        }
      }

      if (W.AudioBuffer && W.AudioBuffer.prototype) {
        const abProto = W.AudioBuffer.prototype;
        const origGetChannelData = abProto.getChannelData;

        const ensureRenderedChannelPerturbed = (audioBuf, channelIndex) => {
          if (!audioBuf || !renderedAudioBuffers.has(audioBuf)) return;
          const ch = Number(channelIndex) | 0;
          let doneSet = perturbedAudioChannels.get(audioBuf);
          if (!doneSet) {
            doneSet = new Set();
            perturbedAudioChannels.set(audioBuf, doneSet);
          }
          if (doneSet.has(ch)) return;
          doneSet.add(ch);
          try {
            const buf = origGetChannelData.call(audioBuf, ch);
            if (!buf || buf.length === 0) return;
            const rng = makeRng(0xaa0d10 ^ ch ^ buf.length);
            const stride = Math.max(1, Math.floor(buf.length / 96));
            for (let i = 0; i < buf.length; i += stride) {
              if (buf[i] === 0) continue;
              buf[i] = buf[i] + (rng() - 0.5) * 1e-7;
            }
          } catch (_) {}
        };

        wrapMethod(abProto, "getChannelData", function (orig, args) {
          const buf = orig.apply(this, args);
          ensureRenderedChannelPerturbed(this, args[0] || 0);
          return buf;
        });

        if (typeof abProto.copyFromChannel === "function") {
          wrapMethod(abProto, "copyFromChannel", function (orig, args) {
            if (this && renderedAudioBuffers.has(this) && args.length >= 2) {
              try {
                ensureRenderedChannelPerturbed(this, args[1] || 0);
              } catch (_) {}
            }
            return orig.apply(this, args);
          });
        }
      }

      if (W.AnalyserNode && W.AnalyserNode.prototype) {
        wrapMethod(W.AnalyserNode.prototype, "getFloatFrequencyData", function (orig, args) {
          const res = orig.apply(this, args);
          const arr = args[0];
          if (arr && arr.length > 0) {
            const rng = makeRng(0xaf1e00 ^ arr.length);
            for (let i = 0; i < arr.length; i += 16) {
              if (!Number.isFinite(arr[i])) continue;
              arr[i] += (rng() - 0.5) * 1e-5;
            }
          }
          return res;
        });
      }
    }

    // 6. ClientRects / DOMRect
    // On Firefox/GeckoView 153, native C++ devPixelsPerPx + font.system.whitelist + font metrics
    // already vary DOMRect / SVGRect naturally with authentic 1/60 CSS app-unit quantization;
    // skipping JS DOMRectReadOnly hooking on Firefox UA prevents breaking Gecko's layout invariants.
    if (!isFirefoxUa && fp.clientRectsMode === "NOISE" && W.DOMRectReadOnly && W.DOMRectReadOnly.prototype) {
      const rProto = W.DOMRectReadOnly.prototype;
      const rawWGet = Object.getOwnPropertyDescriptor(rProto, "width") && Object.getOwnPropertyDescriptor(rProto, "width").get;
      const rawHGet = Object.getOwnPropertyDescriptor(rProto, "height") && Object.getOwnPropertyDescriptor(rProto, "height").get;

      const isFractionalDim = (v) => typeof v === "number" && Number.isFinite(v) && Math.abs(v - Math.round(v)) > 1e-4;

      const tagRect = (r) => {
        if (r && !taggedRectMeta.has(r)) {
          const w = rawWGet ? rawWGet.call(r) : r.width;
          const h = rawHGet ? rawHGet.call(r) : r.height;
          const dw = isFractionalDim(w) ? rectDw : 0;
          const dh = isFractionalDim(h) ? rectDh : 0;
          if (dw !== 0 || dh !== 0) {
            taggedRectMeta.set(r, { dw, dh });
          }
        }
        return r;
      };
      const tagRectList = (list) => {
        if (list && list.length > 0) {
          for (let i = 0; i < list.length; i++) tagRect(list[i]);
        }
        return list;
      };

      if (W.Element && W.Element.prototype) {
        wrapMethod(W.Element.prototype, "getBoundingClientRect", function (orig, args) {
          return tagRect(orig.apply(this, args));
        });
        wrapMethod(W.Element.prototype, "getClientRects", function (orig, args) {
          return tagRectList(orig.apply(this, args));
        });
      }
      if (W.Range && W.Range.prototype) {
        wrapMethod(W.Range.prototype, "getBoundingClientRect", function (orig, args) {
          return tagRect(orig.apply(this, args));
        });
        wrapMethod(W.Range.prototype, "getClientRects", function (orig, args) {
          return tagRectList(orig.apply(this, args));
        });
      }

      wrapGetter(rProto, "width", (val, self) => {
        const m = taggedRectMeta.get(self);
        return m ? val + m.dw : val;
      });
      wrapGetter(rProto, "right", (val, self) => {
        const m = taggedRectMeta.get(self);
        return m ? val + m.dw : val;
      });
      wrapGetter(rProto, "height", (val, self) => {
        const m = taggedRectMeta.get(self);
        return m ? val + m.dh : val;
      });
      wrapGetter(rProto, "bottom", (val, self) => {
        const m = taggedRectMeta.get(self);
        return m ? val + m.dh : val;
      });
      if (W.DOMRect && W.DOMRect.prototype && W.DOMRect.prototype !== rProto) {
        const mutRectProto = W.DOMRect.prototype;
        if (Object.getOwnPropertyDescriptor(mutRectProto, "width")) {
          wrapGetter(mutRectProto, "width", (val, self) => {
            const m = taggedRectMeta.get(self);
            return m ? val + m.dw : val;
          });
        }
        if (Object.getOwnPropertyDescriptor(mutRectProto, "height")) {
          wrapGetter(mutRectProto, "height", (val, self) => {
            const m = taggedRectMeta.get(self);
            return m ? val + m.dh : val;
          });
        }
      }
      wrapMethod(rProto, "toJSON", function (orig, args) {
        const res = orig.apply(this, args);
        const m = taggedRectMeta.get(this);
        if (m && res && typeof res === "object") {
          res.width += m.dw;
          res.right += m.dw;
          res.height += m.dh;
          res.bottom += m.dh;
        }
        return res;
      });
    }

    // 7. MediaDevices (preserves authentic Firefox ungranted behavior: 1 mic + 1 cam with empty IDs & 0 own props;
    // ONLY masks deviceId/groupId via prototype getters when permission has actually been granted!)
    if (fp.mediaDevicesMode === "NOISE" && WNav.mediaDevices) {
      const mdInfoProto = W.MediaDeviceInfo && W.MediaDeviceInfo.prototype;
      if (mdInfoProto) {
        wrapGetter(mdInfoProto, "deviceId", (val, self) => {
          const ov = mediaDeviceOverrideMap.get(self);
          return ov ? ov.deviceId : val;
        });
        wrapGetter(mdInfoProto, "groupId", (val, self) => {
          const ov = mediaDeviceOverrideMap.get(self);
          return ov ? ov.groupId : val;
        });
        wrapMethod(mdInfoProto, "toJSON", function (orig, args) {
          const res = orig.apply(this, args);
          const ov = mediaDeviceOverrideMap.get(this);
          if (ov && res && typeof res === "object") {
            res.deviceId = ov.deviceId;
            res.groupId = ov.groupId;
          }
          return res;
        });
      }

      const mdProto = Object.getPrototypeOf(WNav.mediaDevices) || (W.MediaDevices && W.MediaDevices.prototype);
      wrapMethod(mdProto, "enumerateDevices", function (orig, args) {
        return orig.apply(this, args).then((realList) => {
          if (!Array.isArray(realList) || realList.length === 0) return realList;
          // In ungranted state (all deviceIds empty), Firefox already hides real IDs & returns authentic
          // 0-own-property MediaDeviceInfo objects (1 audioinput + 1 videoinput). Return untouched!
          const anyGranted = realList.some((d) => d && typeof d.deviceId === "string" && d.deviceId.length > 0);
          if (!anyGranted) return realList;

          for (let i = 0; i < realList.length; i++) {
            const dev = realList[i];
            if (!dev) continue;
            const kindSalt = dev.kind === "videoinput" ? 0x200 : dev.kind === "audiooutput" ? 0x300 : 0x100;
            const fakeDevId = isFirefoxUa
              ? hashBase64Id(kindSalt + i + 1)
              : hashHex(kindSalt + i + 1, 64);
            const fakeGrpId = isFirefoxUa
              ? hashBase64Id(kindSalt + 0x50 + (i >> 1))
              : hashHex(kindSalt + 0x50 + (i >> 1), 64);
            mediaDeviceOverrideMap.set(dev, { deviceId: fakeDevId, groupId: fakeGrpId });
          }
          return realList;
        });
      });
    }

    // 8. Geolocation is handled natively in Gecko C++ (geo.provider.network.url + PermissionDelegate)
    // so permissions.query('geolocation'), prompt UX, and 0-own-property native GeolocationPosition stay 100% authentic.

    // 9. WebRTC 4-Way Protection (icecandidate + SDP + getStats, including RFC 2544 TUN 198.18.0.0/15 & CGNAT!)
    if (fp.webRtcMode === "REPLACE" && W.RTCPeerConnection) {
      const pubIp = CFG.effectivePublicIp || "";
      const isPrivateIp = (ip) =>
        /^(10\.|127\.|192\.168\.|169\.254\.|172\.(1[6-9]|2\d|3[01])\.|198\.1[89]\.|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.|0\.0\.0\.0$|fe80:|fc00:|fd|::1$|[a-f0-9-]+\.local$)/i.test(String(ip || "").trim());
      const scrubSdp = (sdp) => {
        if (!sdp) return sdp;
        return sdp
          .split("\r\n")
          .map((line) => {
            if (line.indexOf("a=candidate:") === 0 || line.indexOf("candidate:") === 0) {
              const parts = line.split(" ");
              if (parts.length >= 6 && isPrivateIp(parts[4])) {
                if (!pubIp) return null;
                parts[4] = pubIp;
                return parts.join(" ");
              }
            }
            if (line.indexOf("c=IN IP4 ") === 0) {
              const ip = line.substring(9).trim();
              if (ip !== "0.0.0.0" && isPrivateIp(ip)) {
                return "c=IN IP4 " + (pubIp || "0.0.0.0");
              }
            }
            return line;
          })
          .filter((l) => l !== null)
          .join("\r\n");
      };

      const wrapCandidateListener = (fn) => {
        if (typeof fn !== "function") return fn;
        return function (ev) {
          if (ev && ev.candidate && ev.candidate.candidate) {
            const replaced = scrubSdp(ev.candidate.candidate);
            if (!replaced) return;
            if (replaced !== ev.candidate.candidate) {
              try {
                const cloned = new W.RTCIceCandidate({
                  candidate: replaced,
                  sdpMid: ev.candidate.sdpMid,
                  sdpMLineIndex: ev.candidate.sdpMLineIndex
                });
                const iceEv = typeof W.RTCPeerConnectionIceEvent === "function"
                  ? new W.RTCPeerConnectionIceEvent("icecandidate", { candidate: cloned })
                  : { candidate: cloned };
                return fn.call(this, iceEv);
              } catch (_) {}
            }
          }
          return fn.call(this, ev);
        };
      };

      const rtcProto = W.RTCPeerConnection.prototype;
      wrapMethod(rtcProto, "addEventListener", function (orig, args) {
        if (args[0] === "icecandidate" && typeof args[1] === "function") {
          return orig.call(this, args[0], wrapCandidateListener(args[1]), args[2]);
        }
        return orig.apply(this, args);
      });

      const onIceDesc = Object.getOwnPropertyDescriptor(rtcProto, "onicecandidate");
      if (onIceDesc && typeof onIceDesc.set === "function") {
        const origSet = onIceDesc.set;
        const setter = Object.getOwnPropertyDescriptor({
          set onicecandidate(fn) {
            try {
              return origSet.call(this, wrapCandidateListener(fn));
            } catch (e) {
              cleanErrorForCaller(e, (new W.Error()).stack);
              throw e;
            }
          }
        }, "onicecandidate").set;
        nativeStringMap.set(setter, origToString.call(origSet));
        Object.defineProperty(rtcProto, "onicecandidate", {
          get: onIceDesc.get,
          set: setter,
          enumerable: onIceDesc.enumerable,
          configurable: onIceDesc.configurable
        });
      }

      wrapMethod(rtcProto, "getStats", function (orig, args) {
        return orig.apply(this, args).then((report) => {
          if (!report || typeof report.forEach !== "function") return report;
          try {
            const dropKeys = [];
            report.forEach((stat, key) => {
              if (!stat || typeof stat !== "object") return;
              if (stat.type === "local-candidate") {
                const addr = stat.address || stat.ip || "";
                if (isPrivateIp(addr)) {
                  dropKeys.push(key);
                }
              }
            });
            if (dropKeys.length === 0) return report;
            const filtered = new W.Map();
            report.forEach((stat, key) => {
              if (dropKeys.indexOf(key) === -1) filtered.set(key, stat);
            });
            return filtered;
          } catch (_) {
            return report;
          }
        });
      });

      ["localDescription", "currentLocalDescription", "pendingLocalDescription"].forEach((prop) => {
        wrapGetter(rtcProto, prop, (desc) => {
          if (!desc || !desc.sdp) return desc;
          const cleanSdp = scrubSdp(desc.sdp);
          if (cleanSdp === desc.sdp) return desc;
          if (typeof W.RTCSessionDescription === "function") {
            try {
              return new W.RTCSessionDescription({ type: desc.type, sdp: cleanSdp });
            } catch (_) {}
          }
          return { type: desc.type, sdp: cleanSdp };
        });
      });
    }

    // 10. Timezone & Intl Locale fallback — ONLY patches when native C++ TZ/Locale differs
    if (W.Intl && W.Intl.DateTimeFormat) {
      const targetTz = CFG.effectiveTimezone || "";
      const targetLocale = (Array.isArray(CFG.effectiveLanguages) && CFG.effectiveLanguages.length > 0)
        ? CFG.effectiveLanguages[0]
        : "";

      try {
        const origDTF = W.Intl.DateTimeFormat;
        const resolved = new origDTF().resolvedOptions();
        const currentTz = resolved.timeZone;
        const currentLocale = resolved.locale;
        const needTz = Boolean(targetTz && currentTz !== targetTz);
        const needLocale = Boolean(targetLocale && currentLocale.toLowerCase() !== targetLocale.toLowerCase());

        if (needTz) {
          const computeOffsetMinutes = (dateObj) => {
            try {
              const parts = new origDTF("en-US", {
                timeZone: targetTz,
                timeZoneName: "shortOffset"
              }).formatToParts(dateObj);
              const tzPart = parts.find((p) => p.type === "timeZoneName");
              if (tzPart && tzPart.value) {
                if (tzPart.value === "GMT" || tzPart.value === "UTC") return 0;
                const m = /GMT([+-])(\d{1,2})(?::?(\d{2}))?/.exec(tzPart.value);
                if (m) {
                  const sign = m[1] === "+" ? -1 : 1;
                  return sign * (parseInt(m[2], 10) * 60 + parseInt(m[3] || "0", 10));
                }
              }
            } catch (_) {}
            return null;
          };
          if (computeOffsetMinutes(new W.Date()) !== null) {
            wrapMethod(W.Date.prototype, "getTimezoneOffset", function (orig, args) {
              const realOff = orig.apply(this, args);
              const off = computeOffsetMinutes(this);
              return off !== null ? off : realOff;
            });
          }
        }

        if (needTz || needLocale) {
          const PatchedDTF = function DateTimeFormat(locales, options) {
            const loc = (locales === undefined || locales === null) && needLocale ? targetLocale : locales;
            const opts = options ? Object.assign({}, options) : {};
            if (needTz && !opts.timeZone) opts.timeZone = targetTz;
            if (new.target) {
              return Reflect.construct(origDTF, [loc, opts], new.target);
            }
            return origDTF.call(this, loc, opts);
          };
          PatchedDTF.prototype = origDTF.prototype;
          PatchedDTF.supportedLocalesOf = origDTF.supportedLocalesOf;
          nativeStringMap.set(PatchedDTF, origToString.call(origDTF));
          W.Intl.DateTimeFormat = PatchedDTF;

          wrapMethod(origDTF.prototype, "resolvedOptions", function (orig, args) {
            const opts = orig.apply(this, args);
            if (needTz && (!opts.timeZone || opts.timeZone === currentTz)) opts.timeZone = targetTz;
            if (needLocale && (!opts.locale || opts.locale === currentLocale)) opts.locale = targetLocale;
            return opts;
          });
        }

        if (needLocale && W.Intl.NumberFormat) {
          const origNF = W.Intl.NumberFormat;
          const PatchedNF = function NumberFormat(locales, options) {
            const loc = (locales === undefined || locales === null) ? targetLocale : locales;
            if (new.target) {
              return Reflect.construct(origNF, [loc, options], new.target);
            }
            return origNF.call(this, loc, options);
          };
          PatchedNF.prototype = origNF.prototype;
          PatchedNF.supportedLocalesOf = origNF.supportedLocalesOf;
          nativeStringMap.set(PatchedNF, origToString.call(origNF));
          W.Intl.NumberFormat = PatchedNF;

          ["toLocaleString", "toLocaleDateString", "toLocaleTimeString"].forEach((m) => {
            wrapMethod(W.Date.prototype, m, function (orig, args) {
              const loc = (args[0] === undefined || args[0] === null) ? targetLocale : args[0];
              const opts = args[1] ? Object.assign({}, args[1]) : {};
              if (needTz && !opts.timeZone) opts.timeZone = targetTz;
              return orig.call(this, loc, opts);
            });
          });
        }
      } catch (_) {}
    }

    // 11. Battery API (NEVER expose on Firefox UA; on non-Firefox UA patch real BatteryManager instance!)
    if (!isFirefoxUa && fp.batterySpoofEnabled && typeof WNav.getBattery === "function") {
      const level = Math.max(0.05, Math.min(1.0, Number(fp.batteryLevel || 0.78)));
      const charging = !!fp.batteryCharging;
      const chargingTime = charging ? 1800 : Infinity;
      const dischargingTime = charging ? Infinity : Math.round(level * 28800);
      wrapMethod(navProto, "getBattery", function (orig, args) {
        return orig.apply(this, args).then((realBatt) => {
          if (realBatt && typeof realBatt === "object") {
            try {
              Object.defineProperties(realBatt, {
                charging: { get: () => charging, enumerable: true, configurable: true },
                chargingTime: { get: () => chargingTime, enumerable: true, configurable: true },
                dischargingTime: { get: () => dischargingTime, enumerable: true, configurable: true },
                level: { get: () => level, enumerable: true, configurable: true }
              });
              return realBatt;
            } catch (_) {}
          }
          const bmProto = W.BatteryManager && W.BatteryManager.prototype;
          return createTypedInstance(bmProto, { charging, chargingTime, dischargingTime, level });
        });
      });
    }

    // 11b. Synthetic Sensors (OFF by default on real phones; when explicitly enabled, emit genuine DOM Event instances!)
    if ((fp.gyroscopeEnabled || fp.accelerometerEnabled) && W.EventTarget && W.EventTarget.prototype) {
      const sensorRng = makeRng(0x5e4504);
      let curAlpha = sensorRng() * 360;
      let curBeta = 35 + sensorRng() * 30;
      let curGamma = (sensorRng() - 0.5) * 16;
      const sensorTimers = new WeakMap();

      const invokeListener = (listener, ev) => {
        if (typeof listener === "function") {
          listener.call(W, ev);
        } else if (listener && typeof listener.handleEvent === "function") {
          listener.handleEvent(ev);
        }
      };

      wrapMethod(W.EventTarget.prototype, "addEventListener", function (orig, args) {
        if (this === W) {
          const type = args[0];
          const listener = args[1];
          const opts = args[2];
          const once = Boolean(opts && typeof opts === "object" && opts.once);
          const validListener = typeof listener === "function" || (listener && typeof listener.handleEvent === "function");

          if (fp.gyroscopeEnabled && type === "deviceorientation" && validListener) {
            let active = true;
            const handle = { timer: 0, stop() { active = false; W.clearTimeout(this.timer); } };
            const scheduleNext = () => {
              if (!active) return;
              const delayMs = 55 + Math.floor(sensorRng() * 65);
              handle.timer = W.setTimeout(() => {
                if (!active) return;
                curAlpha = (curAlpha + (sensorRng() - 0.5) * 0.35 + 360) % 360;
                curBeta = Math.max(-90, Math.min(90, curBeta + (sensorRng() - 0.5) * 0.22));
                curGamma = Math.max(-90, Math.min(90, curGamma + (sensorRng() - 0.5) * 0.18));
                try {
                  const ev = typeof W.DeviceOrientationEvent === "function"
                    ? new W.DeviceOrientationEvent("deviceorientation", {
                        alpha: curAlpha,
                        beta: curBeta,
                        gamma: curGamma,
                        absolute: false
                      })
                    : { alpha: curAlpha, beta: curBeta, gamma: curGamma, absolute: false };
                  invokeListener(listener, ev);
                  if (once) {
                    handle.stop();
                    sensorTimers.delete(listener);
                    return;
                  }
                } catch (_) {
                  handle.stop();
                  return;
                }
                scheduleNext();
              }, delayMs);
            };
            sensorTimers.set(listener, handle);
            scheduleNext();
            return;
          }

          if (fp.accelerometerEnabled && type === "devicemotion" && validListener) {
            let active = true;
            const handle = { timer: 0, stop() { active = false; W.clearTimeout(this.timer); } };
            const scheduleNext = () => {
              if (!active) return;
              const delayMs = 55 + Math.floor(sensorRng() * 65);
              handle.timer = W.setTimeout(() => {
                if (!active) return;
                try {
                  const init = {
                    acceleration: {
                      x: (sensorRng() - 0.5) * 0.06,
                      y: (sensorRng() - 0.5) * 0.06,
                      z: (sensorRng() - 0.5) * 0.04
                    },
                    accelerationIncludingGravity: {
                      x: 0.1 + (sensorRng() - 0.5) * 0.08,
                      y: 6.15 + (sensorRng() - 0.5) * 0.08,
                      z: 7.55 + (sensorRng() - 0.5) * 0.08
                    },
                    rotationRate: {
                      alpha: (sensorRng() - 0.5) * 0.12,
                      beta: (sensorRng() - 0.5) * 0.12,
                      gamma: (sensorRng() - 0.5) * 0.1
                    },
                    interval: delayMs
                  };
                  const ev = typeof W.DeviceMotionEvent === "function"
                    ? new W.DeviceMotionEvent("devicemotion", init)
                    : init;
                  invokeListener(listener, ev);
                  if (once) {
                    handle.stop();
                    sensorTimers.delete(listener);
                    return;
                  }
                } catch (_) {
                  handle.stop();
                  return;
                }
                scheduleNext();
              }, delayMs);
            };
            sensorTimers.set(listener, handle);
            scheduleNext();
            return;
          }
        }
        return orig.apply(this, args);
      });

      wrapMethod(W.EventTarget.prototype, "removeEventListener", function (orig, args) {
        if (this === W) {
          const listener = args[1];
          if (listener && sensorTimers.has(listener)) {
            sensorTimers.get(listener).stop();
            sensorTimers.delete(listener);
          }
        }
        return orig.apply(this, args);
      });
    }

    // 12. Bluetooth & WebGPU Toggle
    if (fp.bluetoothMode === "DISABLED" && WNav.bluetooth !== undefined) {
      wrapGetter(navProto, "bluetooth", () => undefined);
    }
    if (fp.webGpuMode === "DISABLED" && WNav.gpu !== undefined) {
      wrapGetter(navProto, "gpu", () => undefined);
    }

    // 13. SpeechVoices Fingerprint
    if (fp.speechVoicesMode === "NOISE" && W.speechSynthesis && typeof W.speechSynthesis.getVoices === "function") {
      const synthProto = Object.getPrototypeOf(W.speechSynthesis) || (W.SpeechSynthesis && W.SpeechSynthesis.prototype);
      const voiceRng = makeRng(0x5bee01);
      const effLangs = Array.isArray(CFG.effectiveLanguages) && CFG.effectiveLanguages.length > 0
        ? CFG.effectiveLanguages
        : ["en-US"];
      const primaryLang = effLangs[0] || "en-US";
      wrapMethod(synthProto, "getVoices", function (orig, args) {
        const list = orig.apply(this, args);
        if (!Array.isArray(list) || list.length <= 1) return list;
        const copy = list.slice();
        for (let i = copy.length - 1; i > 0; i--) {
          const j = Math.floor(voiceRng() * (i + 1));
          const tmp = copy[i];
          copy[i] = copy[j];
          copy[j] = tmp;
        }
        const preferred = copy.filter((v) => v && v.lang && v.lang.toLowerCase().startsWith(primaryLang.slice(0, 2).toLowerCase()));
        return preferred.length > 0 ? preferred : copy.slice(0, Math.max(1, Math.min(4, copy.length)));
      });
    }
  }

  patchRealm(window);
}
