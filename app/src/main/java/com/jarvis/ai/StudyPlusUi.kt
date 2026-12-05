package com.jarvis.ai

private const val PL_CSS = """
*{box-sizing:border-box}
body{margin:0;background:#0B0F14;color:#E6E8EB;font-family:sans-serif;font-size:16px;line-height:1.5}
.top{display:flex;justify-content:space-between;align-items:center;padding:8px 16px;color:#00E5FF;font-size:17px}
.x{font-size:22px;color:#C9D6E4;padding:4px 10px}
.tabs{display:flex;gap:6px;padding:0 12px 8px}
.tab{flex:1;text-align:center;padding:9px 4px;border-radius:18px;background:#141C26;border:1px solid #223042;color:#C9D6E4;font-size:14px}
.tab.on{background:#00E5FF;color:#001018;font-weight:bold}
.pad{padding:4px 14px 40px}
.card{background:#10161F;border:1px solid #1E2A38;border-radius:14px;padding:12px;margin:10px 0}
.warn{border-color:#FFD76A;color:#FFD76A}
.sm{font-size:12px;color:#8A8F98;margin:4px 0}
.err{color:#FF8A8A;font-size:13px}
input,select,textarea{width:100%;background:#121A24;color:#fff;border:1px solid #223042;border-radius:10px;padding:10px;font-size:15px;font-family:inherit;margin:6px 0}
textarea{min-height:90px}
.row{display:flex;gap:8px}
.chk label{display:inline-block;margin:4px 12px 4px 0;font-size:14px}
.chk input{width:auto;margin:0 4px 0 0}
.btn{padding:10px 16px;border-radius:22px;border:0;font-size:14px;background:#1B2A3A;color:#00E5FF;margin:8px 8px 0 0}
.btn.p{background:#00E5FF;color:#001018;font-weight:bold}
.pv{color:#C9D6E4;font-size:14px;margin:6px 0;white-space:pre-wrap}
.badge{font-size:11px;padding:2px 8px;border-radius:10px;background:#223042;color:#C9D6E4}
.l3{background:#5A1C28;color:#FFB4BD}
.l2{background:#4A3A12;color:#FFD76A}
.l1{background:#12402B;color:#8FE3B4}
.item{border-top:1px solid #1E2A38;padding:10px 0}
.item ul{margin:6px 0;padding-left:20px;color:#C9D6E4;font-size:14px}
.dim{opacity:.5}
h3{font-size:16px;color:#7DF9FF;margin:12px 0 4px}
b{color:#FFD76A}
table{border-collapse:collapse;font-size:13px}
.tw{overflow-x:auto;margin:8px 0}
th,td{border:1px solid #2A3646;padding:6px;text-align:left;vertical-align:top}
th{background:#16202C;color:#7DF9FF}
ul,ol{padding-left:22px}
"""

private const val PL_JS1 = """
var TAB='notes',SYL=[],notes=[],weak=[],rem=[],nSub='',edit=null,LANG='mr',ansHtml='',ansBusy=false,planHtml='',msgTxt='',lastTxt='',delAsk='';
function el(i){return document.getElementById(i);}
function esc(s){return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');}
function uid(){return Date.now().toString(36)+Math.floor(Math.random()*1000000).toString(36);}
function J(s,d){try{var v=JSON.parse(s);return v===null?d:v;}catch(e){return d;}}
function pad(n){return n<10?'0'+n:''+n;}
function fmt(ts){var d=new Date(ts);return d.getDate()+'/'+(d.getMonth()+1)+'/'+d.getFullYear()+' '+pad(d.getHours())+':'+pad(d.getMinutes());}
function svN(){Android.save('notes',JSON.stringify(notes));}
function svW(){Android.save('weak',JSON.stringify(weak));}
function svR(){msgTxt=Android.saveReminders(JSON.stringify(rem));}
function inl(s){return esc(s).replace(/\*\*([^*]+)\*\*/g,function(m,a){return '<b>'+a+'</b>';});}
function tcells(r){var t=r.trim();if(t.charAt(0)==='|')t=t.substring(1);if(t.charAt(t.length-1)==='|')t=t.substring(0,t.length-1);return t.split('|');}
function md(src){
  var L=String(src).replace(/\r/g,'').split('\n'),h='',i=0,m;
  while(i<L.length){
    var s=L[i].trim();
    if(s===''){i++;continue;}
    m=s.match(/^(#{1,4})\s+(.*)/);
    if(m){h+='<h3>'+inl(m[2])+'</h3>';i++;continue;}
    if(s.charAt(0)==='|'){
      var rows=[];
      while(i<L.length&&L[i].trim().charAt(0)==='|'){rows.push(L[i].trim());i++;}
      h+='<div class="tw"><table>';
      var first=true;
      for(var r=0;r<rows.length;r++){
        if(rows[r].indexOf('--')>=0&&rows[r].replace(/[|:\s-]/g,'')==='')continue;
        var cs=tcells(rows[r]);
        h+='<tr>';
        for(var c=0;c<cs.length;c++){h+=(first?'<th>':'<td>')+inl(cs[c].trim())+(first?'</th>':'</td>');}
        h+='</tr>';
        first=false;
      }
      h+='</table></div>';
      continue;
    }
    if(/^[-*]\s+/.test(s)){
      h+='<ul>';
      while(i<L.length&&/^[-*]\s+/.test(L[i].trim())){h+='<li>'+inl(L[i].trim().replace(/^[-*]\s+/,''))+'</li>';i++;}
      h+='</ul>';
      continue;
    }
    if(/^\d+[.)]\s+/.test(s)){
      h+='<ol>';
      while(i<L.length&&/^\d+[.)]\s+/.test(L[i].trim())){h+='<li>'+inl(L[i].trim().replace(/^\d+[.)]\s+/,''))+'</li>';i++;}
      h+='</ol>';
      continue;
    }
    var p=[];
    while(i<L.length&&L[i].trim()!==''){
      var u=L[i].trim();
      if(/^#{1,4}\s/.test(u)||u.charAt(0)==='|'||/^[-*]\s+/.test(u)||/^\d+[.)]\s+/.test(u))break;
      p.push(u);i++;
    }
    if(p.length===0){p.push(s);i++;}
    h+='<p>'+inl(p.join(' '))+'</p>';
  }
  return h;
}
function subOpts(sel,allLabel){
  var h=allLabel?'<option value="">'+allLabel+'</option>':'';
  for(var i=0;i<SYL.length;i++){h+='<option value="'+esc(SYL[i].n)+'"'+(SYL[i].n===sel?' selected':'')+'>'+esc('Y'+SYL[i].y+' · '+SYL[i].n)+'</option>';}
  return h;
}
function chOpts(sub,sel){
  var h='<option value="">- chapter (ऐच्छिक) -</option>';
  for(var i=0;i<SYL.length;i++){
    if(SYL[i].n===sub){
      for(var k=0;k<SYL[i].c.length;k++){
        var t=(k+1)+'. '+SYL[i].c[k];
        h+='<option value="'+esc(t)+'"'+(t===sel?' selected':'')+'>'+esc(t)+'</option>';
      }
    }
  }
  return h;
}
function draw(){
  var T=[['notes','📒 नोट्स'],['weak','⚠ कमकुवत'],['rem','⏰ आठवण']];
  var h='<div class="top"><b>माझा अभ्यास</b><span class="x" onclick="Android.close()">✕</span></div><div class="tabs">';
  for(var i=0;i<T.length;i++){h+='<div class="tab'+(TAB===T[i][0]?' on':'')+'" onclick="TAB=\''+T[i][0]+'\';edit=null;delAsk=\'\';draw()">'+T[i][1]+'</div>';}
  h+='</div><div class="pad">';
  if(TAB==='notes')h+=viewNotes();else if(TAB==='weak')h+=viewWeak();else h+=viewRem();
  h+='</div>';
  el('app').innerHTML=h;
}
function findBy(arr,id){for(var i=0;i<arr.length;i++){if(arr[i].id===id)return arr[i];}return null;}
function viewNotes(){
  if(edit!==null)return noteForm();
  var h='<select id="nsel" onchange="nSub=this.value;ansHtml=\'\';draw()">'+subOpts(nSub,'सगळे विषय')+'</select>';
  h+='<button class="btn p" onclick="edit={id:\'\'};draw()">＋ नवीन note</button>';
  var list=notes.filter(function(x){return nSub===''||x.sub===nSub;});
  list.sort(function(a,b){return b.ts-a.ts;});
  if(list.length===0)h+='<p class="sm">अजून notes नाहीत. वर ＋ दाबून लिही.</p>';
  for(var i=0;i<list.length;i++){
    var x=list[i];
    h+='<div class="card"><b>'+esc(x.title)+'</b><div class="sm">'+esc(x.sub)+(x.ch?' · '+esc(x.ch):'')+' · '+fmt(x.ts)+'</div><div class="pv">'+esc(x.text.substring(0,160))+(x.text.length>160?'…':'')+'</div>';
    h+='<button class="btn" onclick="edit={id:\''+x.id+'\'};draw()">उघडा / बदला</button>';
    h+='<button class="btn" onclick="delN(\''+x.id+'\')">'+(delAsk===x.id?'पक्कं? 🗑':'🗑')+'</button></div>';
  }
  h+='<div class="card"><b>notes वर प्रश्न</b><div class="sm">वर निवडलेल्या विषयाच्या notes वरून. प्रश्न विचारल्यावर तुझ्या notes Gemini ला जातात.</div>';
  h+='<textarea id="q" placeholder="प्रश्न लिही (माझ्यावर प्रश्न साठी ऐच्छिक)"></textarea>';
  h+='<button class="btn p" onclick="askNotes(\'ans\')">उत्तर द्या</button><button class="btn" onclick="askNotes(\'quiz\')">माझ्यावर प्रश्न</button>';
  h+='<div id="ans">'+(ansBusy?'<p class="sm">विचार करतोय…</p>':ansHtml)+'</div></div>';
  return h;
}
function noteForm(){
  var n=findBy(notes,edit.id);
  var sub=n?n.sub:(nSub||SYL[0].n);
  var h='<div class="card"><b>'+(n?'note बदला':'नवीन note')+'</b>';
  h+='<select id="fs" onchange="el(\'fc\').innerHTML=chOpts(this.value,\'\')">'+subOpts(sub,'')+'</select>';
  h+='<select id="fc">'+chOpts(sub,n?n.ch:'')+'</select>';
  h+='<input id="ft" placeholder="शीर्षक" value="'+esc(n?n.title:'')+'">';
  h+='<textarea id="fx" style="min-height:240px" placeholder="तुझ्या notes इथे लिही">'+esc(n?n.text:'')+'</textarea>';
  h+='<button class="btn p" onclick="saveN()">सेव्ह</button><button class="btn" onclick="edit=null;draw()">रद्द</button><div id="fmsg" class="err"></div></div>';
  return h;
}
function saveN(){
  var x=el('fx').value.trim(),t=el('ft').value.trim(),sub=el('fs').value,ch=el('fc').value;
  if(!x){el('fmsg').textContent='notes लिही.';return;}
  if(!t)t=x.substring(0,30);
  var n=findBy(notes,edit.id);
  if(n){n.title=t;n.text=x;n.sub=sub;n.ch=ch;n.ts=Date.now();}
  else{notes.push({id:uid(),sub:sub,ch:ch,title:t,text:x,ts:Date.now()});}
  svN();nSub=sub;edit=null;draw();
}
function delN(id){
  if(delAsk===id){notes=notes.filter(function(x){return x.id!==id;});svN();delAsk='';}
  else{delAsk=id;}
  draw();
}
function langName(){return LANG==='en'?'clear simple English':'simple Marathi (Devanagari) with technical terms in English in brackets';}
function askNotes(mode){
  var q=el('q').value.trim();
  var list=notes.filter(function(x){return nSub===''||x.sub===nSub;});
  if(list.length===0){ansHtml='<p class="err">आधी या विषयाच्या notes लिही.</p>';el('ans').innerHTML=ansHtml;return;}
  if(mode==='ans'&&!q){ansHtml='<p class="err">प्रश्न लिही.</p>';el('ans').innerHTML=ansHtml;return;}
  var ctx='';
  for(var i=0;i<list.length;i++){
    var x=list[i];
    ctx+='## '+x.title+' ['+x.sub+(x.ch?' / '+x.ch:'')+']\n'+x.text+'\n\n';
    if(ctx.length>14000)break;
  }
  var sys,prompt;
  if(mode==='ans'){
    sys='You are a kind GNM nursing tutor for Indian students. Answer the question using the student notes first. If the notes do not contain the answer, say so clearly in one line, then answer from standard Indian Nursing Council GNM textbook knowledge and mark that part as: Not in your notes. Use markdown with **bold** key terms. Never invent facts. Write in '+langName()+'.';
    prompt='STUDENT NOTES:\n'+ctx+'\nQUESTION: '+q;
  }else{
    sys='Create 8 exam-style questions (a mix of short and long answer) strictly from the student notes. After each question write the model answer in 2 to 4 lines taken from the notes. Use markdown with headings ## Q1, ## Q2 and so on. Write in '+langName()+'.';
    prompt='STUDENT NOTES:\n'+ctx+(q?'\nFocus on: '+q:'');
  }
  ansBusy=true;el('ans').innerHTML='<p class="sm">विचार करतोय…</p>';
  Android.ask('ans',sys,prompt);
}
window.onAns=function(id,text,err){
  var h=err?'<p class="err">'+esc(err)+'</p>':md(text)+'<button class="btn" onclick="Android.copy(lastTxt)">Copy</button>';
  if(!err)lastTxt=text;
  if(id==='ans'){ansBusy=false;ansHtml=h;if(TAB==='notes'&&edit===null&&el('ans'))el('ans').innerHTML=h;}
  else{planHtml=h;if(TAB==='weak'&&el('plan'))el('plan').innerHTML=h;}
};
"""

private const val PL_JS2 = """
function lvlName(l){return l===3?'खूप कमकुवत':(l===2?'मध्यम':'थोडं कमकुवत');}
function score(w){var days=w.last?Math.min(14,(Date.now()-w.last)/86400000):14;return w.lvl*3+days-(w.n||0)*0.5;}
function nextExam(){
  var b=null,now=Date.now();
  for(var i=0;i<rem.length;i++){var r=rem[i];if(r.type==='exam'&&!r.done&&r.ts>now&&(b===null||r.ts<b.ts))b=r;}
  return b;
}
function viewWeak(){
  var h='';
  var ex=nextExam();
  if(ex){h+='<div class="card warn">📌 '+esc(ex.title)+': '+Math.ceil((ex.ts-Date.now())/86400000)+' दिवस बाकी</div>';}
  var pl=weak.slice().sort(function(a,b){return score(b)-score(a);}).slice(0,3);
  h+='<div class="card"><b>आजचा अभ्यास प्लॅन</b>';
  if(pl.length===0)h+='<p class="sm">खाली कमकुवत विषय जोडा, मग इथे आजचा प्लॅन दिसेल.</p>';
  for(var i=0;i<pl.length;i++){
    var w=pl[i];
    h+='<div class="item"><b>'+(i+1)+'. '+esc(w.sub)+(w.ch?' · '+esc(w.ch):'')+'</b> <span class="badge l'+w.lvl+'">'+lvlName(w.lvl)+'</span>';
    if(w.note)h+='<div class="sm">'+esc(w.note)+'</div>';
    h+='<ul><li>नोट्स वाच आणि मुख्य मुद्दे लिही (15 मि.)</li><li>5 प्रश्न सोडव किंवा स्वतःला विचार (10 मि.)</li><li>न बघता तोंडी उजळणी (5 मि.)</li></ul>';
    h+='<button class="btn p" onclick="did(\''+w.id+'\')">✔ आज केलं</button><button class="btn" onclick="goN(\''+w.id+'\')">📒 नोट्स</button></div>';
  }
  h+='<button class="btn" onclick="aiPlan()">🤖 7 दिवसांचा AI प्लॅन</button><div id="plan">'+planHtml+'</div></div>';
  var s0=SYL.length>0?SYL[0].n:'';
  h+='<div class="card"><b>कमकुवत विषय जोडा</b>';
  h+='<select id="ws" onchange="el(\'wc\').innerHTML=chOpts(this.value,\'\')">'+subOpts(s0,'')+'</select>';
  h+='<select id="wc">'+chOpts(s0,'')+'</select>';
  h+='<select id="wl"><option value="3">खूप कमकुवत</option><option value="2" selected>मध्यम</option><option value="1">थोडं कमकुवत</option></select>';
  h+='<input id="wn" placeholder="काय अवघड वाटतं? (ऐच्छिक)">';
  h+='<button class="btn p" onclick="addW()">＋ जोडा</button></div>';
  var all=weak.slice().sort(function(a,b){return b.lvl-a.lvl;});
  if(all.length>0)h+='<div class="card"><b>सगळे कमकुवत विषय ('+all.length+')</b>';
  for(var k=0;k<all.length;k++){
    var v=all[k];
    h+='<div class="item"><b>'+esc(v.sub)+(v.ch?' · '+esc(v.ch):'')+'</b> <span class="badge l'+v.lvl+'">'+lvlName(v.lvl)+'</span>';
    h+='<div class="sm">अभ्यास केला: '+(v.n||0)+' वेळा'+(v.last?' · शेवटचा '+fmt(v.last):'')+'</div>';
    h+='<button class="btn" onclick="better(\''+v.id+'\')">सुधारलं (पातळी कमी)</button><button class="btn" onclick="delW(\''+v.id+'\')">'+(delAsk===v.id?'पक्कं? 🗑':'🗑')+'</button></div>';
  }
  if(all.length>0)h+='</div>';
  return h;
}
function addW(){
  weak.push({id:uid(),sub:el('ws').value,ch:el('wc').value,lvl:parseInt(el('wl').value),note:el('wn').value.trim(),last:0,n:0,ts:Date.now()});
  svW();draw();
}
function did(id){var w=findBy(weak,id);if(w){w.last=Date.now();w.n=(w.n||0)+1;svW();draw();}}
function goN(id){var w=findBy(weak,id);if(w){nSub=w.sub;TAB='notes';edit=null;draw();}}
function better(id){
  var w=findBy(weak,id);
  if(w){if(w.lvl>1){w.lvl=w.lvl-1;}else{weak=weak.filter(function(x){return x.id!==id;});}svW();draw();}
}
function delW(id){
  if(delAsk===id){weak=weak.filter(function(x){return x.id!==id;});svW();delAsk='';}
  else{delAsk=id;}
  draw();
}
function aiPlan(){
  if(weak.length===0){planHtml='<p class="err">आधी कमकुवत विषय जोडा.</p>';el('plan').innerHTML=planHtml;return;}
  var t='WEAK TOPICS:\n';
  for(var i=0;i<weak.length;i++){var w=weak[i];t+='- '+w.sub+(w.ch?' / '+w.ch:'')+' | level '+w.lvl+' of 3 | studied '+(w.n||0)+' times'+(w.note?' | '+w.note:'')+'\n';}
  var ex=nextExam();
  if(ex)t+='\nNEXT EXAM: '+ex.title+' on '+fmt(ex.ts)+'. Today is '+fmt(Date.now())+'.\n';
  var sys='You are a study coach for an Indian GNM nursing student. Make a realistic 7 day study plan (about 2 hours per day) that gives more time to the weaker topics, repeats topics for revision, and ends with a self-test day. Use markdown: one ## heading per day with short bullet tasks. Write in '+langName()+'.';
  planHtml='<p class="sm">प्लॅन बनवतोय…</p>';el('plan').innerHTML=planHtml;
  Android.ask('plan',sys,t);
}
function left(ts){
  var m=Math.round((ts-Date.now())/60000);
  if(m<0)return 'झालं';
  if(m<60)return m+' मि. बाकी';
  if(m<1440)return Math.round(m/60)+' तास बाकी';
  return Math.round(m/1440)+' दिवस बाकी';
}
function viewRem(){
  var h='<div class="card"><b>नवीन आठवण</b><input id="rt" placeholder="काय? उदा. Anatomy परीक्षा">';
  h+='<select id="ry"><option value="exam">परीक्षा</option><option value="study">अभ्यास</option><option value="other">इतर</option></select>';
  h+='<div class="row"><input id="rd" type="date"><input id="rh" type="time" value="08:00"></div><div class="sm">आधी आठवण:</div><div class="chk">';
  var P=[[0,'वेळेवर'],[60,'1 तास आधी'],[1440,'1 दिवस आधी'],[2880,'2 दिवस आधी'],[10080,'7 दिवस आधी']];
  for(var i=0;i<P.length;i++){h+='<label><input type="checkbox" class="pc" value="'+P[i][0]+'"'+((P[i][0]===0||P[i][0]===1440)?' checked':'')+'>'+P[i][1]+'</label>';}
  h+='</div><button class="btn p" onclick="addR()">＋ सेव्ह</button><div id="rmsg" class="sm">'+esc(msgTxt)+'</div></div>';
  var L=rem.slice().sort(function(a,b){return a.ts-b.ts;});
  if(L.length===0)h+='<p class="sm">अजून आठवणी नाहीत.</p>';
  var tn={exam:'परीक्षा',study:'अभ्यास',other:'इतर'};
  for(var k=0;k<L.length;k++){
    var r=L[k];
    h+='<div class="card'+((r.done||r.ts<Date.now())?' dim':'')+'"><b>'+esc(r.title)+'</b> <span class="badge">'+tn[r.type]+'</span>';
    h+='<div class="sm">'+fmt(r.ts)+' · '+(r.done?'पूर्ण':left(r.ts))+'</div>';
    h+='<button class="btn" onclick="doneR(\''+r.id+'\')">'+(r.done?'↩ परत चालू':'✔ झालं')+'</button>';
    h+='<button class="btn" onclick="cal(\''+r.id+'\')">📅 Calendar</button>';
    h+='<button class="btn" onclick="delR(\''+r.id+'\')">'+(delAsk===r.id?'पक्कं? 🗑':'🗑')+'</button></div>';
  }
  return h;
}
function addR(){
  var t=el('rt').value.trim(),d=el('rd').value,hh=el('rh').value||'08:00';
  if(!t||!d){el('rmsg').textContent='शीर्षक आणि तारीख लिही.';return;}
  var ts=new Date(d+'T'+hh).getTime();
  if(isNaN(ts)){el('rmsg').textContent='तारीख बरोबर नाही.';return;}
  var pre=[],cs=document.getElementsByClassName('pc');
  for(var i=0;i<cs.length;i++){if(cs[i].checked)pre.push(parseInt(cs[i].value));}
  if(pre.length===0)pre.push(0);
  rem.push({id:uid(),title:t,type:el('ry').value,ts:ts,pre:pre,done:false});
  if(!Android.notifOk())Android.askNotif();
  svR();draw();
}
function cal(id){var r=findBy(rem,id);if(r)Android.calendar(r.title,r.ts);}
function doneR(id){var r=findBy(rem,id);if(r){r.done=!r.done;svR();draw();}}
function delR(id){
  if(delAsk===id){rem=rem.filter(function(x){return x.id!==id;});svR();delAsk='';}
  else{delAsk=id;}
  draw();
}
function init(){
  var L=Android.syllabus().split('\n');
  for(var i=0;i<L.length;i++){
    var p=L[i].split('|');
    if(p.length<5)continue;
    SYL.push({y:p[0],n:p[1],m:p[2],c:p[4].split(';')});
  }
  if(SYL.length===0)SYL.push({y:'1',n:'सामान्य',m:'',c:[]});
  notes=J(Android.load('notes'),[]);
  weak=J(Android.load('weak'),[]);
  rem=J(Android.load('reminders'),[]);
  draw();
}
init();
"""

object StudyPlusUi {
    fun page(): String {
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>" + PL_CSS + "</style></head><body><div id=\"app\"></div><script>" +
            PL_JS1 + PL_JS2 + "</script></body></html>"
    }
}
