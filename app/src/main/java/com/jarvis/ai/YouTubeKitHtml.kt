package com.jarvis.ai

internal const val YK_PAGE_HTML = """<!DOCTYPE html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
*{box-sizing:border-box}
body{margin:0;padding:14px;background:#0B0F14;color:#E6E8EB;font-family:sans-serif;font-size:16px;line-height:1.5}
.hide{display:none}
.small{font-size:13px;color:#8A8F98;margin-top:8px}
.err{color:#FF8A8A}
.chip{display:inline-block;padding:8px 14px;border-radius:18px;background:#141C26;border:1px solid #223042;color:#C9D6E4;font-size:14px;margin:0 8px 8px 0}
.chip.on{background:#FF6B6B;color:#1A0000;border-color:#FF6B6B;font-weight:bold}
textarea{width:100%;min-height:90px;background:#121A24;color:#fff;border:1px solid #223042;border-radius:14px;padding:12px;font-size:16px;font-family:inherit;margin:8px 0}
input.tx{width:100%;background:#121A24;color:#fff;border:1px solid #223042;border-radius:10px;padding:10px;font-size:15px;margin:4px 0}
.btn{padding:11px 16px;border-radius:22px;border:0;font-size:15px;background:#1B2A3A;color:#FF9A9A;margin:6px 6px 0 0}
.btn.p{background:#FF6B6B;color:#1A0000;font-weight:bold}
.cp{padding:5px 12px;border-radius:14px;border:0;background:#16202C;color:#7DF9FF;font-size:13px}
#stbox{padding:16px;border-radius:14px;background:#10161F;color:#FF9A9A;margin:12px 0}
.card{background:#10161F;border:1px solid #1E2A38;border-radius:16px;padding:12px 14px;margin:10px 0}
.row{display:flex;align-items:center;justify-content:space-between;gap:8px}
.card .h{font-weight:bold;color:#FF9A9A;font-size:15px}
.pre{white-space:pre-wrap;word-wrap:break-word}
.tt{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:8px 0;border-bottom:1px solid #1E2A38}
.cnt{font-size:12px;color:#8A8F98}
.tag{display:inline-block;background:#16202C;border-radius:12px;padding:3px 10px;font-size:13px;margin:0 6px 6px 0;color:#C9D6E4}
.hi{display:flex;align-items:center;justify-content:space-between;gap:8px;background:#10161F;border:1px solid #1E2A38;border-radius:14px;padding:10px 14px;margin:8px 0}
label.ck{display:block;padding:6px 0;font-size:15px}
.sm{color:#8A8F98;font-size:13px}
.sb{display:inline-block;min-width:34px;text-align:center;padding:6px 8px;border-radius:12px;background:#141C26;border:1px solid #223042;color:#C9D6E4;font-size:13px;margin:0 6px 6px 0}
.sb.on{background:#FF6B6B;color:#1A0000;border-color:#FF6B6B}
.page{min-height:320px;background-color:#FFFDF2;background-image:linear-gradient(transparent 27px,#BFD7EA 28px);background-size:100% 28px;border-radius:8px;padding:10px 14px 16px 44px;position:relative;color:#1B3A8A;font-family:"Comic Sans MS","Segoe Print","Bradley Hand",cursive,sans-serif;box-shadow:0 2px 10px rgba(0,0,0,.6);margin-top:10px;line-height:28px}
.page:before{content:"";position:absolute;left:32px;top:0;bottom:0;width:2px;background:#E57373}
.page:after{content:"";position:absolute;left:5px;top:0;bottom:0;width:14px;background-image:radial-gradient(circle at 7px 14px,#0B0F14 5px,transparent 6px);background-size:14px 28px;background-repeat:repeat-y}
.pg-emoji{position:absolute;right:10px;top:6px;font-size:34px;line-height:40px}
.pg-title{font-size:21px;font-weight:bold;color:#C62828;text-decoration:underline wavy #C62828;padding-right:48px;min-height:28px}
.pg-text{font-size:19px;line-height:28px;margin-top:6px;white-space:pre-wrap;word-wrap:break-word}
.pg-text .rest{color:transparent}
.pg-text .cw{background:#FFF176;border-radius:3px}
.cur{display:inline-block;width:2px;height:20px;background:#C62828;vertical-align:text-bottom;animation:bl 1s steps(1) infinite}
@keyframes bl{50%{opacity:0}}
.pg-b{margin-top:12px}
.pb{background:#FFF59D;border:2px solid #F9A825;border-radius:6px 12px 8px 10px;padding:2px 10px;margin:6px 0;font-size:15px;line-height:24px;color:#7A4B00;transition:opacity .5s}
.pb.hid{opacity:0}
</style></head><body>

<div id="home">
  <div class="small">video कशावर आहे? (विषय किंवा कल्पना लिहा)</div>
  <textarea id="topic" placeholder="उदा. BP कसं मोजायचं, हात धुण्याच्या 6 पायऱ्या, Anatomy chapter 3 सोपं"></textarea>
  <div class="small">भाषा (तू निवड)</div><div id="c_lang"></div>
  <div class="small">प्रकार</div><div id="c_fmt"></div>
  <div class="small">विषयाचा प्रकार</div><div id="c_kind"></div>
  <div>
    <button class="btn p" onclick="go()">किट बनवा ✨</button>
    <button class="btn" onclick="showHist()">📚 मागचे</button>
    <button class="btn" onclick="openDraft()">🎬 मागचा video खर्डा</button>
  </div>
  <div id="err" class="small err"></div>
  <div class="small">तुमचा विषय Google च्या Gemini कडे जातो. तुमचं YouTube खाते जोडलेलं नाही. सगळं तुम्ही स्वतः Studio मध्ये paste करता. AI चुकू शकतो. आरोग्याची माहिती पुस्तक किंवा शिक्षकांकडून तपासा.</div>
</div>

<div id="st" class="hide"><div id="stbox">किट बनवतोय…</div><button class="btn" onclick="Android.cancel();view('home')">रद्द करा</button></div>

<div id="res" class="hide">
  <div>
    <button class="btn" onclick="view('home')">← नवं किट</button>
    <button class="btn p" onclick="makeDraft()">🎬 Video खर्डा बनवा</button>
    <button class="btn p" onclick="Android.copy(plainAll)">सगळं Copy</button>
    <button class="btn" onclick="Android.share(plainAll)">Share</button>
    <button class="btn" onclick="Android.openYouTube()">▶ YouTube उघडा</button>
    <button class="btn" onclick="Android.openStudio()">Studio उघडा</button>
  </div>
  <div id="doc"></div>
</div>

<div id="hist" class="hide"></div>

<div id="draft" class="hide">
  <div>
    <button class="btn" onclick="stopAll();view('res')">← किट</button>
    <button class="btn" onclick="moreAudio()">🎙️ राहिलेला आवाज बनवा</button>
    <button class="btn" onclick="clearDraft()">🗑️ खर्डा पुसा</button>
  </div>
  <div id="dinfo" class="small"></div>
  <div id="dstat" class="small" style="color:#FF9A9A"></div>
  <div id="slide"></div>
  <div id="ctl"></div>
  <div id="strip"></div>
  <div id="edit"></div>
  <div class="card"><div class="h">⚠️ लक्षात ठेवा</div><div class="small">हा फक्त AI चा खर्डा आहे. स्वतःचा आवाज, चेहरा किंवा खरं प्रात्यक्षिक जोडलं तर video वेगळा आणि सुरक्षित ठरतो. आरोग्याची माहिती पुस्तक किंवा शिक्षकांकडून तपासा.</div></div>
</div>

<script>
var O={lang:'mr',fmt:'long',kind:'study'};
var VIEWS=['home','st','res','hist','draft'];
var CP=[],plainAll='',LAST=null;
var DR=null,dcur=0,playing=false,auto=false,TM=[],TIC=null,TTI=null;
var G=[],GW=[],TT=0;
var CHK=['Title आणि Thumbnail ठरवलं','"Made for kids?" चं उत्तर दिलं (हे सांगणं सक्तीचं आहे)','AI ने बनवलेलं किंवा बदललेलं खरं वाटणारं दृश्य असेल तर YouTube ला तसं सांगितलं','दुसऱ्याचं गाणं, क्लिप किंवा फोटो (copyright) वापरलं नाही','आरोग्याची माहिती पुस्तक किंवा शिक्षकांकडून तपासली; डोस किंवा उपचार सांगितले नाहीत','रुग्णाचा फोटो, नाव किंवा ओळख कुठेही दिसत नाही','Subtitles तपासले','आधी Private ठेवून पाहिलं, मग Public किंवा Schedule केलं','Playlist आणि End screen जोडलं','Pinned comment आणि Post टाकला'];

function el(i){return document.getElementById(i);}
function esc(s){return String(s==null?'':s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');}
function arr(x){return Array.isArray(x)?x:[];}
function view(n){
  for(var i=0;i<VIEWS.length;i++){el(VIEWS[i]).className=(VIEWS[i]===n)?'':'hide';}
  window.scrollTo(0,0);
}
function chips(id,list,cur,cb){
  var d=el(id);d.innerHTML='';
  for(var i=0;i<list.length;i++){
    (function(v,l){
      var b=document.createElement('span');
      b.className='chip'+(v===cur?' on':'');
      b.textContent=l;
      b.onclick=function(){cb(v);};
      d.appendChild(b);
    })(list[i][0],list[i][1]);
  }
}
function drawHome(){
  chips('c_lang',[['mr','मराठी'],['hi','हिंदी'],['en','English']],O.lang,function(v){O.lang=v;drawHome();});
  chips('c_fmt',[['long','मोठा video'],['shorts','Shorts']],O.fmt,function(v){O.fmt=v;drawHome();});
  chips('c_kind',[['study','शैक्षणिक (GNM)'],['health','आरोग्य जागरूकता'],['other','इतर']],O.kind,function(v){O.kind=v;drawHome();});
}
function go(){
  el('err').textContent='';
  var t=el('topic').value.trim();
  if(!t){el('topic').focus();return;}
  if(!Android.hasKey()){el('err').textContent='Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.';return;}
  Android.optsPut(JSON.stringify(O));
  view('st');el('stbox').textContent='किट बनवतोय… 20 ते 40 सेकंद लागतील';
  Android.run(t,O.lang,O.fmt,O.kind);
}
function ykRes(js,err){
  if(err){view('home');el('err').textContent=err;return;}
  try{render(JSON.parse(js));view('res');}
  catch(e){view('home');el('err').textContent='उत्तर नीट आलं नाही. पुन्हा प्रयत्न करा.';}
}

function cb(t){CP.push(t);return '<button class="cp" onclick="Android.copy(CP['+(CP.length-1)+'])">Copy</button>';}
function card(title,body,copyText){
  return '<div class="card"><div class="row"><div class="h">'+title+'</div>'+(copyText?cb(copyText):'')+'</div>'+body+'</div>';
}
function tagsText(tags){
  var out=[],len=0;
  for(var i=0;i<tags.length;i++){
    var t=String(tags[i]).replace(/^#/,'').trim();
    if(!t)continue;
    if(len+t.length+2>470)break;
    out.push(t);len+=t.length+2;
  }
  return out.join(', ');
}
function fullDesc(d){
  var t=String(d.description||'');
  var ch=arr(d.chapters);
  if(ch.length){t+='\n\n⏱️ Chapters:\n';for(var i=0;i<ch.length;i++)t+=ch[i].time+' '+ch[i].title+'\n';}
  var hs=arr(d.hashtags);
  if(hs.length)t+='\n'+hs.join(' ');
  if(d.disclaimer)t+='\n\n'+d.disclaimer;
  return t;
}
function scriptText(d){
  var s=d.script||{},t='';
  if(d.hook)t+='🎣 Hook: '+d.hook+'\n\n';
  if(s.intro)t+=s.intro+'\n\n';
  var p=arr(s.parts);
  for(var i=0;i<p.length;i++){t+=(i+1)+'. '+(p[i].heading||'')+(p[i].minutes?' ('+p[i].minutes+')':'')+'\n'+(p[i].text||'')+'\n\n';}
  if(s.outro)t+=s.outro;
  return t.trim();
}
function postText(d){
  var p=d.post||{},t=String(p.text||'');
  var o=arr(p.poll_options);
  if(p.poll_question){t+='\n\n📊 '+p.poll_question;for(var i=0;i<o.length;i++)t+='\n- '+o[i];}
  return t;
}
function render(d){
  LAST=d;CP=[];
  var h='',i,titles=arr(d.titles);
  h+='<div class="card"><div class="h">🏷️ Title (5 पर्याय)</div>';
  for(i=0;i<titles.length;i++){
    var star=(titles[i]===d.best_title)?'⭐ ':'';
    h+='<div class="tt"><div>'+star+esc(titles[i])+' <span class="cnt">('+String(titles[i]).length+')</span></div>'+cb(titles[i])+'</div>';
  }
  h+='</div>';
  if(d.hook)h+=card('🎣 पहिले 10 सेकंद (Hook)','<div class="pre">'+esc(d.hook)+'</div>',d.hook);
  var sc=scriptText(d);
  if(sc){
    var s=d.script||{},b='';
    if(s.intro)b+='<p class="pre">'+esc(s.intro)+'</p>';
    var p=arr(s.parts);
    for(i=0;i<p.length;i++)b+='<p><b>'+(i+1)+'. '+esc(p[i].heading||'')+'</b> <span class="sm">'+esc(p[i].minutes||'')+'</span><br><span class="pre">'+esc(p[i].text||'')+'</span></p>';
    if(s.outro)b+='<p class="pre">'+esc(s.outro)+'</p>';
    h+=card('📝 Script',b,sc);
  }
  var fd=fullDesc(d);
  h+=card('📄 Description (तयार)','<div class="pre">'+esc(fd)+'</div>',fd);
  var tg=arr(d.tags),tt=tagsText(tg);
  if(tt){
    var tb='';
    for(i=0;i<tg.length;i++)tb+='<span class="tag">'+esc(tg[i])+'</span>';
    h+=card('🔖 Tags ('+tt.length+' अक्षरं)',tb,tt);
  }
  var ch=arr(d.chapters);
  if(ch.length){
    var cbd='';
    for(i=0;i<ch.length;i++)cbd+='<div>'+esc(ch[i].time)+' '+esc(ch[i].title)+'</div>';
    h+=card('⏱️ Chapters',cbd,ch.map(function(c){return c.time+' '+c.title;}).join('\n'));
  }
  var th=d.thumbnail||{};
  if(th.text||th.idea){
    var tbd='<div><b>मजकूर:</b> '+esc(th.text||'')+'</div><div><b>कल्पना:</b> '+esc(th.idea||'')+'</div><div><b>रंग:</b> '+esc(th.colors||'')+'</div>';
    h+=card('🖼️ Thumbnail',tbd,'Thumbnail मजकूर: '+(th.text||'')+'\n'+(th.idea||'')+'\nरंग: '+(th.colors||''));
  }
  if(d.pinned_comment)h+=card('📌 Pinned comment','<div class="pre">'+esc(d.pinned_comment)+'</div>',d.pinned_comment);
  var pt=postText(d);
  if(pt)h+=card('📣 Post (Community post)','<div class="pre">'+esc(pt)+'</div><div class="sm">YouTube app मध्ये Create → Post मध्ये paste करा.</div>',pt);
  var sh=arr(d.shorts);
  if(sh.length){
    var sb='',st='';
    for(i=0;i<sh.length;i++){
      sb+='<p><b>'+(i+1)+'. '+esc(sh[i].idea||'')+'</b><br>🎣 '+esc(sh[i].hook||'')+'<br><span class="pre">'+esc(sh[i].script||'')+'</span></p>';
      st+=(i+1)+'. '+(sh[i].idea||'')+'\n'+(sh[i].hook||'')+'\n'+(sh[i].script||'')+'\n\n';
    }
    h+=card('📱 Shorts कल्पना',sb,st.trim());
  }
  var ck='';
  for(i=0;i<CHK.length;i++)ck+='<label class="ck"><input type="checkbox"> '+esc(CHK[i])+'</label>';
  h+=card('✅ Upload करण्याआधी',ck,'');
  el('doc').innerHTML=h;
  plainAll=titles.join('\n')+'\n\n'+scriptText(d)+'\n\n'+fd+'\n\nTags: '+tt+'\n\nPinned comment: '+(d.pinned_comment||'')+'\n\nPost:\n'+pt;
}

function showHist(){
  var a=[];
  try{a=JSON.parse(Android.listKits());}catch(e){}
  var h='<div><button class="btn" onclick="view(\'home\')">← मागे</button></div>';
  if(a.length===0)h+='<p class="small">अजून काही नाही.</p>';
  for(var i=0;i<a.length;i++){
    h+='<div class="hi"><div onclick="openK(\''+a[i].id+'\')"><b>'+esc(a[i].title)+'</b></div><button class="btn" onclick="delK(\''+a[i].id+'\')">🗑️</button></div>';
  }
  el('hist').innerHTML=h;view('hist');
}
function openK(id){
  try{render(JSON.parse(Android.getKit(id)));view('res');}
  catch(e){showHist();}
}
function delK(id){Android.delKit(id);showHist();}

/* ---------- Video खर्डा ---------- */
function clearTm(){for(var i=0;i<TM.length;i++)clearTimeout(TM[i]);TM=[];}
function stopTick(){
  if(TIC){clearInterval(TIC);TIC=null;}
  if(TTI){clearInterval(TTI);TTI=null;}
}
function totalMs(){var t=0;if(DR&&DR.scenes)for(var i=0;i<DR.scenes.length;i++)t+=DR.scenes[i].ms||0;return t;}
function stopAll(){Android.stopPlay();clearTm();stopTick();playing=false;auto=false;}
function makeDraft(){
  if(!LAST)return;
  stopAll();DR=null;dcur=0;
  view('draft');
  el('dstat').textContent='सुरू करतोय… 1 ते 3 मिनिटं लागू शकतात';
  el('dinfo').textContent='';el('slide').innerHTML='';el('ctl').innerHTML='';el('strip').innerHTML='';el('edit').innerHTML='';
  Android.makeDraft(JSON.stringify(LAST),O.lang,O.fmt);
}
function openDraft(){
  var s=Android.draftGet();
  if(!s){el('err').textContent='अजून video खर्डा नाही.';return;}
  try{DR=JSON.parse(s);}catch(e){return;}
  dcur=0;stopAll();view('draft');el('dstat').textContent='';renderDraft();
}
function clearDraft(){stopAll();Android.draftClear();DR=null;view('home');}
function ykDraft(js,err){
  if(err){view('draft');el('dstat').textContent=err;return;}
  if(!js)return;
  try{DR=JSON.parse(js);}catch(e){return;}
  if(dcur>=DR.scenes.length)dcur=0;
  if(!playing)renderDraft();
  else{updateInfo();}
}
function ykProg(m){el('dstat').textContent=m;}
function updateInfo(){
  if(!DR||!DR.scenes)return;
  var n=DR.scenes.length,ready=0,i;
  for(i=0;i<n;i++){if(DR.scenes[i].ms>0)ready++;}
  var sec=Math.round(totalMs()/1000);
  el('dinfo').textContent=ready+' / '+n+' भागांचा आवाज तयार • एकूण '+Math.floor(sec/60)+' मि '+(sec%60)+' से';
}

/* ---- वहीचं पान आणि आवाजाबरोबर लिहिणं (typography) ---- */
function graphemes(s){
  try{
    if(window.Intl&&Intl.Segmenter){
      var sg=new Intl.Segmenter(undefined,{granularity:'grapheme'});
      return Array.from(sg.segment(s),function(x){return x.segment;});
    }
  }catch(e){}
  return Array.from(s);
}
function wOf(g){
  if('।.?!'.indexOf(g)>=0)return 9;
  if(',;:'.indexOf(g)>=0)return 4;
  if(g===' ')return 0.6;
  return 1;
}
function prepType(text){
  G=graphemes(text);GW=[];
  var t=0;
  for(var i=0;i<G.length;i++){t+=wOf(G[i]);GW.push(t);}
  TT=t;
}
function idxAt(frac){
  var target=frac*TT,lo=0,hi=G.length;
  while(lo<hi){
    var mid=(lo+hi)>>1;
    if(GW[mid]<target)lo=mid+1;else hi=mid;
  }
  return Math.min(G.length,lo);
}
function textHtml(n){
  var a=G.slice(0,n).join(''),b=G.slice(n).join('');
  var k=a.lastIndexOf(' ');
  var done=a.slice(0,k+1),word=a.slice(k+1);
  return esc(done)+'<span class="cw">'+esc(word)+'</span><span class="cur"></span><span class="rest">'+esc(b)+'</span>';
}
function pageHtml(s,mode){
  var h='<div class="page"><div class="pg-emoji">'+esc(s.emoji||'')+'</div><div class="pg-title" id="pgT">'+(mode==='static'?esc(s.title||''):'')+'</div>';
  h+='<div class="pg-text" id="pgX">'+(mode==='static'?esc(s.narration||''):'')+'</div><div class="pg-b" id="pgB">';
  var b=arr(s.bullets);
  for(var k=0;k<b.length;k++)h+='<div id="b'+k+'" class="pb'+(mode==='static'?'':' hid')+'">📌 '+esc(b[k])+'</div>';
  return h+'</div></div>';
}
function typeTitle(t){
  if(TTI){clearInterval(TTI);TTI=null;}
  var g=graphemes(t),k=0;
  var e=el('pgT');
  if(!e)return;
  e.textContent='';
  TTI=setInterval(function(){
    k++;
    var e2=el('pgT');
    if(!e2||k>g.length){clearInterval(TTI);TTI=null;return;}
    e2.textContent=g.slice(0,k).join('');
  },45);
}
function keepVisible(){
  var c=document.querySelector('.cur');
  if(!c)return;
  var r=c.getBoundingClientRect();
  if(r.bottom>window.innerHeight-90)window.scrollBy(0,r.bottom-(window.innerHeight-120));
}
function startTick(i){
  var s=DR.scenes[i];
  prepType(String(s.narration||''));
  if(TIC){clearInterval(TIC);TIC=null;}
  var t0=Date.now();
  var ms=(s.ms>0)?s.ms:Math.max(3000,G.length*60);
  var nb=arr(s.bullets).length;
  TIC=setInterval(function(){
    var pos=(s.ms>0)?Android.pos():(Date.now()-t0);
    var frac=Math.min(1,pos/(ms*0.93));
    var n=idxAt(frac);
    var x=el('pgX');
    if(x)x.innerHTML=textHtml(n);
    for(var k=0;k<nb;k++){
      var th=0.5+0.4*(k/nb);
      var e=el('b'+k);
      if(e&&frac>=th)e.className='pb';
    }
    keepVisible();
  },70);
}
function renderDraft(){
  if(!DR||!DR.scenes||!DR.scenes.length)return;
  var n=DR.scenes.length,i;
  updateInfo();
  el('slide').innerHTML=pageHtml(DR.scenes[dcur],'static');
  var st='';
  for(i=0;i<n;i++)st+='<span class="sb'+(i===dcur?' on':'')+'" onclick="goScene('+i+')">'+(i+1)+(DR.scenes[i].ms>0?'🔊':'⏳')+'</span>';
  el('strip').innerHTML=st;
  drawCtl();drawEdit();
}
function drawCtl(){
  el('ctl').innerHTML='<button class="btn" onclick="prevS()">⏮</button><button class="btn p" onclick="togglePlay()">'+(playing?'⏸ थांबवा':'▶ पहा')+'</button><button class="btn" onclick="nextS()">⏭</button><button class="btn" onclick="playAll()">▶ सुरुवातीपासून सगळं</button>';
}
function drawEdit(){
  var s=DR.scenes[dcur];
  el('edit').innerHTML='<div class="card"><div class="h">✏️ भाग '+(dcur+1)+' बदला</div><div class="small">शीर्षक</div><input class="tx" id="e_t" value="'+esc(s.title||'').replace(/"/g,'&quot;')+'"><div class="small">मुद्दे (प्रत्येक ओळीत एक)</div><textarea id="e_b" style="min-height:80px">'+esc(arr(s.bullets).join('\n'))+'</textarea><div class="small">बोलायचा मजकूर</div><textarea id="e_n">'+esc(s.narration||'')+'</textarea><button class="btn" onclick="saveS()">सेव + आवाज पुन्हा बनव</button></div>';
}
function goScene(i){stopAll();dcur=i;renderDraft();}
function prevS(){stopAll();if(dcur>0)dcur--;renderDraft();}
function nextS(){stopAll();if(DR&&dcur<DR.scenes.length-1)dcur++;renderDraft();}
function togglePlay(){
  if(playing){stopAll();renderDraft();return;}
  auto=true;playScene(dcur);
}
function playAll(){stopAll();dcur=0;auto=true;playScene(0);}
function playScene(i){
  dcur=i;
  var s=DR.scenes[i];
  clearTm();stopTick();playing=true;
  el('slide').innerHTML=pageHtml(s,'play');
  typeTitle(String(s.title||''));
  var sb=document.querySelectorAll('.sb');
  for(var q=0;q<sb.length;q++)sb[q].className='sb'+(q===i?' on':'');
  drawCtl();
  startTick(i);
  if(s.ms>0)Android.playScene(i);
  else TM.push(setTimeout(function(){ykSceneDone(i,'');},Math.max(3000,String(s.narration||'').length*60)));
}
function ykSceneDone(i,err){
  if(!playing||i!==dcur)return;
  if(err==='err'){stopAll();renderDraft();return;}
  if(auto&&i+1<DR.scenes.length){playScene(i+1);}
  else{stopAll();renderDraft();}
}
function saveS(){
  stopAll();
  var b=el('e_b').value.split('\n'),out=[];
  for(var i=0;i<b.length;i++){var t=b[i].trim();if(t)out.push(t);}
  el('dstat').textContent='आवाज पुन्हा बनवतोय…';
  Android.saveScene(dcur,el('e_t').value.trim(),JSON.stringify(out),el('e_n').value.trim());
}
function moreAudio(){
  stopAll();
  el('dstat').textContent='आवाज बनवतोय…';
  Android.moreAudio();
}

try{var o=JSON.parse(Android.optsGet());if(o&&typeof o==='object'){for(var k in o){O[k]=o[k];}}}catch(e){}
drawHome();
view('home');
</script></body></html>"""
