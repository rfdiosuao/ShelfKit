let updatePhase='idle',releaseInfo=null
function showUpdate(){
 $('upgrade').showModal()
 if(['idle','current','error'].includes(updatePhase))requestUpdate('check')
}
function requestUpdate(action){
 if(!window.Phone||!Phone.update)return updateState('error',0,releaseInfo)
 if(action==='check')updateState('checking',0,null)
 if(action==='download')updateState('loading',0,releaseInfo)
 Phone.update(action)
}
function updateState(state,pct,info){
 if(state==='busy'){if(updatePhase==='checking')$('upgradeStatus').textContent='正在检查更新…';return}
 updatePhase=state;releaseInfo=info
 const size=info?(info.size/1048576).toFixed(1)+' MB':''
 const ready=state==='ready'||state==='blocked'
 const visible=info&&['available','ready','blocked'].includes(state)
 const tag=info?info.tag:''
 const soon=Number(localStorage.updateLater||0)>Date.now()&&localStorage.updateTag===tag
 $('mode').classList.toggle('hasUpdate',!!visible&&!soon)
 $('updateHint').classList.toggle('available',!!visible)
 $('updateHint').textContent=visible?tag+(ready?' · 待安装':' · 可下载'):state==='loading'?'下载中 '+pct+'%':state==='checking'?'检查中…':installedVersion
 $('upgradeTitle').textContent=info?'扫货册 '+tag:'版本更新'
 $('releaseNotes').hidden=!info||!info.notes
 $('releaseNotes').textContent=info?info.notes:''
 $('transfer').hidden=state!=='loading'
 $('transfer').value=pct
 const [message,button,action]=({
  checking:['正在检查更新…','检查中'],
  current:['已是最新版本','再次检查','check'],
  available:['安装包 '+size,'下载更新','download'],
  loading:['正在下载 '+pct+'%','下载中'],
  ready:['已校验安装包，安装后保留商品和设置。','立即安装','install'],
  blocked:['请允许扫货册安装应用，再回来继续。','继续安装','install'],
  error:[info?'下载或校验失败，请重试。':'暂时连不上 GitHub，请稍后重试。','重试',info?'download':'check']
 })[state]||['','检查更新','check']
 $('upgradeStatus').textContent=message
 $('upgradeAction').textContent=button
 $('upgradeAction').disabled=!action
 $('upgradeAction').onclick=()=>requestUpdate(action)
}
$('postpone').onclick=()=>{
 if(releaseInfo){
  localStorage.updateTag=releaseInfo.tag
  localStorage.updateLater=String(Date.now()+86400000)
  $('mode').classList.remove('hasUpdate')
 }
 dismiss($('upgrade'))
}
const installedVersion=window.Phone?.version?'v'+Phone.version():''
function saveUpdatePreference(){
 if(!window.Phone?.setPreload)return
 const enabled=$('preload').checked
 if(enabled===Phone.preload())return
 Phone.setPreload(enabled)
 if(enabled&&!['checking','loading','ready','blocked'].includes(updatePhase))requestUpdate('auto')
}
if(installedVersion){
 $('installed').textContent='当前版本 '+installedVersion
 $('updateHint').textContent=installedVersion
 if(Phone.preload())requestUpdate('auto')
}
