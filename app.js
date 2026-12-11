const screens=[...document.querySelectorAll('.screen')];
function show(id,btn){
  screens.forEach(s=>s.classList.toggle('active',s.id===id));
  document.querySelectorAll('nav button').forEach(b=>b.classList.remove('active'));
  if(btn)btn.classList.add('active');
  else{
    const b=[...document.querySelectorAll('nav button')].find(x=>x.getAttribute('onclick')?.includes("'"+id+"'"));
    if(b)b.classList.add('active');
  }
  window.scrollTo(0,0);
}
function openLearn(v){show('learn');document.getElementById('learnTitle').textContent='Apprendre — '+v}
function selectVoice(el,v){
  document.querySelectorAll('.voice-list button').forEach(b=>b.style.outline='none');
  el.style.outline='2px solid #a99fff';
  document.getElementById('learnTitle').textContent='Apprendre — '+v;
}

const input=document.getElementById('fileInput');
const fileUrls=new Map();
let currentImage=null;
let imageScale=1;

function getFileUrl(file){
  if(!fileUrls.has(file))fileUrls.set(file,URL.createObjectURL(file));
  return fileUrls.get(file);
}
function isPdf(file){
  return file.type==='application/pdf'||file.name.toLowerCase().endsWith('.pdf');
}
function openScore(file){
  const url=getFileUrl(file);
  const area=document.getElementById('pdfArea');
  document.getElementById('viewerTitle').textContent=file.name;
  area.innerHTML='';
  currentImage=null;
  imageScale=1;

  const toolbar=document.createElement('div');
  toolbar.className='viewer-toolbar';
  const openLink=document.createElement('a');
  openLink.href=url;
  openLink.target='_blank';
  openLink.rel='noopener';
  openLink.className='viewer-action';
  openLink.textContent='Ouvrir séparément';
  toolbar.append(openLink);

  const download=document.createElement('a');
  download.href=url;
  download.download=file.name;
  download.className='viewer-action';
  download.textContent='Télécharger';
  toolbar.append(download);

  if(isPdf(file)){
    const frame=document.createElement('iframe');
    frame.title='Lecteur PDF : '+file.name;
    frame.src=url+'#toolbar=1&navpanes=0';
    frame.className='pdf-frame';
    area.append(toolbar,frame);
    const hint=document.createElement('p');
    hint.className='viewer-hint';
    hint.textContent="Si le PDF ne s'affiche pas ici, touche « Ouvrir séparément » ou « Télécharger » pour l'ouvrir avec ton lecteur PDF.";
    area.append(hint);
  }else{
    const zoomControls=document.createElement('div');
    zoomControls.className='zoom-controls';
    const minus=document.createElement('button');
    minus.type='button';minus.textContent='−';minus.setAttribute('aria-label','Réduire');
    minus.onclick=()=>setImageZoom(imageScale-0.2);
    const reset=document.createElement('button');
    reset.type='button';reset.textContent='Réinitialiser';
    reset.onclick=()=>setImageZoom(1);
    const plus=document.createElement('button');
    plus.type='button';plus.textContent='+';plus.setAttribute('aria-label','Agrandir');
    plus.onclick=()=>setImageZoom(imageScale+0.2);
    zoomControls.append(minus,reset,plus);
    const imageWrap=document.createElement('div');
    imageWrap.className='image-wrap';
    const img=document.createElement('img');
    img.src=url;img.alt='Partition '+file.name;img.className='score-image';
    currentImage=img;
    imageWrap.append(img);
    area.append(toolbar,zoomControls,imageWrap);
  }
  show('viewer');
}
function setImageZoom(value){
  if(!currentImage)return;
  imageScale=Math.max(0.4,Math.min(4,value));
  currentImage.style.transform='scale('+imageScale+')';
}
input.addEventListener('change',()=>{
  const file=input.files&&input.files[0];
  if(!file)return;
  const allowed=isPdf(file)||/^image\/(png|jpeg)$/.test(file.type)||/\.(png|jpe?g)$/i.test(file.name);
  if(!allowed){alert('Format non pris en charge. Choisis un PDF, JPG ou PNG.');input.value='';return;}
  const list=document.getElementById('scoreList');
  const empty=list.querySelector('.empty');
  if(empty)empty.remove();
  const item=document.createElement('div');
  item.className='score-item';
  const icon=document.createElement('span');icon.className='fileicon';icon.textContent=isPdf(file)?'PDF':'▧';
  const details=document.createElement('div');
  const name=document.createElement('b');name.textContent=file.name;
  const size=document.createElement('small');size.textContent=(file.size/1024/1024).toFixed(2)+' Mo · disponible dans cette session';
  details.append(name,size);
  const button=document.createElement('button');button.type='button';button.textContent='Ouvrir';
  button.addEventListener('click',()=>openScore(file));
  item.append(icon,details,button);list.append(item);
  document.getElementById('trackTitle').textContent=file.name;
  show('scores');
  input.value='';
});

let playing=false,progress=0,timer=null;
function togglePlay(){
  playing=!playing;
  document.getElementById('playBtn').textContent=playing?'Ⅱ':'▶';
  if(playing){
    timer=setInterval(()=>{
      progress=Math.min(100,progress+1);
      document.getElementById('progress').style.width=progress+'%';
      if(progress>=100)togglePlay();
    },500);
  }else clearInterval(timer);
}
function rewind(){progress=0;document.getElementById('progress').style.width='0%'}
function forward(){progress=Math.min(100,progress+10);document.getElementById('progress').style.width=progress+'%'}
if('serviceWorker'in navigator){
  window.addEventListener('load',()=>navigator.serviceWorker.register('./sw.js').catch(()=>{}));
}