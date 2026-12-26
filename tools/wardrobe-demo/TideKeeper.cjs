'use strict'
// Rebuild the original TideKeeper BBModel using Node.js. No third-party assets or dependencies.
const fs = require('node:fs')
const path = require('node:path')
const {createHash} = require('node:crypto')
const {deflateSync} = require('node:zlib')
const palette = ['0b1829','152942','234763','396681','047785','09a6ad','42ddd6','cbffef',
  '743f26','bb6a32','ec9f43','ffdc84','ecede2','8aa4b1','df5146','ff9a71']
function word(n) { const b=Buffer.alloc(4);b.writeUInt32BE(n>>>0);return b }
function chunk(type, data) {
  const bytes=Buffer.concat([Buffer.from(type),data])
  let crc=0xffffffff
  for (const b of bytes) {
    crc^=b
    for(let i=0;i<8;i++)crc=crc&1 ? (crc>>>1)^0xedb88320 : crc>>>1
  }
  return Buffer.concat([word(data.length),bytes,word(~crc)])
}
function texture() {
  const line=Buffer.concat([Buffer.of(0),...palette.map(s=>Buffer.from(s+'ff','hex'))])
  const bytes=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),
    chunk('IHDR',Buffer.concat([word(16),word(16),Buffer.of(8,6,0,0,0)])),
    chunk('IDAT',deflateSync(Buffer.concat(Array(16).fill(line)))),chunk('IEND',Buffer.alloc(0))])
  return 'data:image/png;base64,'+bytes.toString('base64')
}
const id=s=>createHash('sha256').update('3pFashion/TideKeeper/'+s).digest('hex').slice(0,32)
  .replace(/^(.{8})(.{4})(.{4})(.{4})(.*)$/,'$1-$2-$3-$4-$5')
const elements=[]
function box(name, x,y,z,w,h,d, color, top=color, side=color) {
  const faces={}
  for (const face of ['up','down','north','south','west','east']) {
    const c = face==='up'?top:face==='north'||face==='south'?color:side
    faces[face]={texture:0,uv:[c+.2,.2,c+.8,.8]}
  }
  const uuid=id(name+elements.length)
  elements.push({type:'cube',name,uuid,origin:[x,y,z],from:[x-w/2,y-h/2,z-d/2],to:[x+w/2,y+h/2,z+d/2],faces})
  return uuid
}
function group(name,origin,children) { return {name,origin,uuid:id(name),children} }
function arm(side) {
  const s=side, x=s*5.7
  return group(s>0?'right_arm':'left_arm',[x,22,0],[
    box('sleeve',x,19.2,0,3.5,6.5,4.1,2,3,1),
    box('epaulette',x,22.25,0,3.95,1.3,4.4,9,11,10),
    box('trim',x,21.35,0,3.75,.55,4.25,10),
    box('cuff',x,16.65,0,3.8,1.75,4.5,4,6,5),
    box('band',x,15.8,0,3.95,.6,4.6,10,11,9),
    group('glove'+s,[x,16,0],[
      box('mitten',x,14.4,0,3.1,2.65,3.4,1,2,0),
      box('thumb',x-s*1.4,14.65,-1.25,1.25,1.8,1.45,2),
      box('stud',x,14.75,-1.75,1.5,.85,.28,11)
    ])
  ])
}
function leg(s) {
  const x=s*2
  return group(s>0?'right_leg':'left_leg',[x,12,0],[
    box('trousers',x,8.2,0,3.7,7.6,3.9,1,1,0),
    box('gaiter',x,3,0,3.8,5.3,4.25,2,3,1),
    box('brass',x,5.3,0,3.95,.7,4.4,9,10),
    box('boot',x,1.5,-.68,3.9,2.4,5.5,1,2,0),
    box('sole',x,.4,-.7,3.95,.8,5.65,0)
  ])
}
const head = group('head',[0,24,0],[
  box('hood',0,27.8,.15,9.3,8.4,8.3,4,5,2),
  box('lens rim',0,27.75,-4,8.8,6.7,1.4,10,11,9),
  box('glass',0,27.75,-4.5,7.8,5.7,1,0),
  box('reflection',-2.65,29.9,-5.06,1.5,.55,.17,3),
  ...[-1,1].flatMap(s=>[
    box('signal',s*1.85,27.55,-5.1,1.35,2.4,.5,6),
    box('spark',s*1.85,27.85,-5.4,.65,1,.18,7),
    box('ear',s*4.8,27.25,0,1.25,3.85,3.85,9,11,10),
    box('cap',s*5.4,27.25,0,.52,2.6,2.6,6,6,5)
  ]),
  box('jaw',0,25.55,-5,2.1,.38,.3,5),
  box('hat brim',0,31.25,-.9,10.45,.9,10.55,1,2,0),
  box('hat',0,32.6,.1,9.5,2.4,8.8,2,3,1),
  box('hat band',0,32.15,.1,9.75,.85,9,4,6,5),
  box('crown',0,33.9,.15,8.05,.55,7.8,2,3),
  box('badge',0,32.6,-4.65,2.6,2.45,.85,10,11,9),
  box('compass',0,32.65,-5.08,1.15,1.3,.28,7)
])
const torso=group('body',[0,12,0],[
  box('coat',0,17.2,0,8,11.7,5,1,2,0),
  box('coat seam',0,16.75,-2.5,.55,9,.25,9),
  box('lapel',-2.1,19,-2.51,2.5,4,.3,2),
  box('brass pin',-2.1,19.6,-2.7,1.4,1.5,.4,11),
  ...[15,17.1,19.2].map(y=>box('button',.9,y,-2.7,.7,.7,.45,10)),
  box('belt',0,13.7,0,8.5,1.6,5.4,8,9),
  box('clasp',0,13.8,-2.7,2.3,1.8,.6,10,11),
  box('buckle',0,13.8,-3.04,1,.8,.23,1),
  box('trim',0,11.4,0,8.3,.7,5.4,4,6),
  box('scarf',0,23,-.1,9.3,2.9,6.9,5,6,4),
  box('hem',0,22.2,-.2,9.7,1,7.2,4,5),
  box('knot',2.3,22.35,-3.56,2.4,2.7,1.65,6,7,5),
  group('ribbon',[2.2,21.9,-3],[
    box('ribbon',2.2,19,-3.13,2.15,6.25,.8,5,6,4),
    box('end',2.2,16.25,-3.2,2.25,.95,.9,6)
  ]),
  box('tank',0,17.4,3.5,5.8,8.4,2.75,3,10,2),
  box('gauge',0,17.4,5,3,4,.6,6)
])
function channel(bone, keys, channel='rotation') {
  return [id(bone),{name:bone,type:'bone',keyframes:keys.map(([time,x=0,y=0,z=0])=>({
    channel,time,interpolation:'catmullrom',data_points:[{x,y,z}]
  }))}]
}
function clip(label,length,tracks,loop='once') {
  return {name:'animation.keeper.'+label,uuid:id('clip'+label),length,loop,animators:Object.fromEntries(tracks)}
}
const doc={
  meta:{format_version:'4.10',model_format:'free'},name:'TideKeeper',resolution:{width:16,height:16},
  setting:{type:'outfit',hideHead:true,hideChest:true,hideArmLeft:true,hideArmRight:true,hideLegLeft:true,hideLegRight:true,
    hideLeftItem:true,hideRightItem:true},hideCape:true,hideElytra:true,
  hideHeadArmour:true,hideChestArmour:true,hideLegsArmour:true,hideFeetArmour:true,
  textures:[{name:'TideKeeper.png',uuid:id('palette'),id:'0',source:texture()}],
  elements,outliner:[torso,head,arm(1),arm(-1),leg(1),leg(-1)],
  animations:[
    clip('idle',2.8,[
      channel('head',[[0],[1.4,0,.32,0],[2.8]],'position'),
      channel('ribbon',[[0,-3],[1.4,-12,0,-4],[2.8,-3]])
    ],'loop'),
    clip('greet',2.2,[
      channel('right_arm',[[0],[.38,14,0,120],[.68,12,0,141],[.97,16,0,113],[1.27,12,0,143],[1.56,15,0,118],[1.79,12,0,130],[2.2]]),
      channel('glove1',[[0],[.44,0,0,18],[.78,0,0,-14],[1.1,0,0,18],[1.4,0,0,-14],[1.78,0,0,15],[2.2]]),
      channel('head',[[0],[.58,-5,0,-8],[1.56,2,0,-6],[2.2]])
    ]),
    clip('nod',1.35,[channel('head',[[0],[.28,-19],[.57,3],[.83,-16],[1.1,1],[1.35]])]),
    clip('bow',1.85,[
      channel('body',[[0],[.63,-29],[1.12,-29],[1.85]]),
      channel('head',[[0],[.63,0,-1.52,-5.84],[1.12,0,-1.52,-5.84],[1.85]],'position'),
      channel('right_arm',[[0],[.63,34,7,-31],[1.12,34,7,-31],[1.85]]),
      channel('left_arm',[[0],[.63,34,-7,31],[1.12,34,-7,31],[1.85]]),
      channel('ribbon',[[0],[.63,22],[1.25,22],[1.85]])
    ])
  ]
}
// The arms are separate humanoid attachment roots. Move both shoulders with the torso pivot.
for (const bone of ['right_arm','left_arm']) {
  const armKeys=doc.animations[3].animators[id(bone)].keyframes
  armKeys.push(...channel(bone,[[0],[.63,0,-1.25,-4.85],[1.12,0,-1.25,-4.85],[1.85]],'position')[1].keyframes)
}
const headKeys=doc.animations[3].animators[id('head')].keyframes
headKeys.push(...channel('head',[[0],[.63,-39],[1.12,-39],[1.85]])[1].keyframes)
const out=path.resolve(process.argv[2] || path.join(__dirname,'../../examples/0.10.0/npc'))
fs.mkdirSync(out,{recursive:true})
fs.writeFileSync(path.join(out,'TideKeeper.bbmodel'),JSON.stringify(doc,null,2)+'\n')
console.log('TideKeeper',elements.length,'cubes',doc.animations.length,'clips')
