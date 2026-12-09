/* Aetherwild: a touch-first Babylon.js island adventure. */
(() => {
  'use strict';
  const B = BABYLON;
  const canvas = document.getElementById('world');
  const engine = new B.Engine(canvas, true, { preserveDrawingBuffer: false, stencil: true, doNotHandleContextLost: false }, true);
  engine.setHardwareScalingLevel(Math.min(window.devicePixelRatio || 1, 1.35));

  const scene = new B.Scene(engine);
  scene.clearColor = new B.Color4(.49, .75, .83, 1);
  scene.fogMode = B.Scene.FOGMODE_EXP2;
  scene.fogColor = new B.Color3(.49, .75, .83);
  scene.fogDensity = .0021;
  scene.imageProcessingConfiguration.toneMappingEnabled = true;
  scene.imageProcessingConfiguration.toneMappingType = B.ImageProcessingConfiguration.TONEMAPPING_ACES;
  scene.imageProcessingConfiguration.exposure = 1.05;
  scene.imageProcessingConfiguration.contrast = 1.12;
  scene.skipPointerMovePicking = true;

  const camera = new B.ArcRotateCamera('island-camera', Math.PI, 1.18, 13.5, new B.Vector3(0, 1.4, 0), scene);
  camera.lowerBetaLimit = .48; camera.upperBetaLimit = 1.46;
  camera.lowerRadiusLimit = 6.2; camera.upperRadiusLimit = 28;
  camera.wheelPrecision = 80; camera.panningSensibility = 0;
  camera.inertia = .72; camera.angularSensibilityX = 650; camera.angularSensibilityY = 780;
  camera.attachControl(canvas, true);

  const hemi = new B.HemisphericLight('sky-fill', new B.Vector3(0, 1, 0), scene);
  hemi.intensity = .92; hemi.diffuse = new B.Color3(.82, .91, 1); hemi.groundColor = new B.Color3(.24, .31, .24);
  const sun = new B.DirectionalLight('late-afternoon-sun', new B.Vector3(-.45, -1, .34), scene);
  sun.position = new B.Vector3(-38, 60, -20); sun.intensity = 2.0;
  const shadows = new B.ShadowGenerator(1024, sun);
  shadows.useBlurExponentialShadowMap = true; shadows.blurKernel = 12; shadows.setDarkness(.24);
  const glow = new B.GlowLayer('starlight', scene, { blurKernelSize: 32 }); glow.intensity = .42;

  const C = (hex) => B.Color3.FromHexString(hex);
  const material = (name, hex, roughness = .8, metallic = 0) => {
    const m = new B.PBRMaterial(name, scene); m.albedoColor = C(hex); m.roughness = roughness; m.metallic = metallic; return m;
  };
  const mat = {
    grass: new B.PBRMaterial('meadow-ground', scene),
    sand: material('warm-coast-sand', '#d9c193', .95),
    path: material('worn-sandstone-path', '#b7a37d', .92),
    bark: material('cedar-bark', '#644b37', .94),
    roof: material('burnt-clay-roof', '#9f5743', .76),
    roofBlue: material('weathered-slate-roof', '#526b73', .82),
    glass: material('sea-glass-windows', '#8bc8c6', .23, .08),
    door: material('walnut-door', '#604238', .86),
    leaf1: material('deep-pine', '#28664f', .93),
    leaf2: material('fern-green', '#3f8359', .91),
    leaf3: material('sunlit-leaf', '#5b9860', .9),
    rock: material('weathered-rock', '#727d75', .96),
    snow: material('mountain-mist', '#d6dfd4', .74),
    gold: material('antique-gold', '#e2b45c', .31, .58),
    wood: material('dock-oak', '#886342', .87),
    cloth: material('traveler-teal-cloak', '#327c78', .68),
    trousers: material('deep-indigo-trousers', '#283b53', .82),
    skin: material('warm-copper-skin', '#c78d63', .78),
    hair: material('dark-auburn-hair', '#4a342d', .9),
    leather: material('trail-leather', '#82543d', .88),
  };
  mat.grass.useVertexColors = true; mat.grass.albedoColor = B.Color3.White(); mat.grass.roughness = .98;
  mat.grass.specularColor = new B.Color3(.045, .055, .035);

  const WORLD = 43;
  const smooth = (a, b, x) => { const t = B.Scalar.Clamp((x-a)/(b-a), 0, 1); return t*t*(3-2*t); };
  function heightAt(x, z) {
    const r = Math.hypot(x, z);
    const hill = 7.6*Math.exp(-((x+20)**2+(z-12)**2)/145) + 6.2*Math.exp(-((x-22)**2+(z+13)**2)/165) + 4.3*Math.exp(-((x-7)**2+(z-25)**2)/110);
    const detail = .38*Math.sin(x*.2)*Math.cos(z*.17) + .2*Math.sin((x+z)*.32) + .12*Math.cos((x-z)*.42);
    const coast = Math.max(0, r-32)*1.55;
    return .55 + hill + detail - coast;
  }
  function groundColor(x,z,h) {
    const r = Math.hypot(x,z);
    if (r > 31.3) return new B.Color4(.76,.67,.49,1);
    if (h > 7.0) return new B.Color4(.39,.48,.43,1);
    if (h > 4.2) return new B.Color4(.39,.53,.42,1);
    const v = .94 + .055*Math.sin(x*1.7+z*.83)*Math.cos(z*1.11);
    return new B.Color4(.36*v,.57*v,.37*v,1);
  }
  function createTerrain() {
    const mesh = new B.Mesh('Aetherwild sculpted island', scene);
    const divisions = 152, extent = 54, step = extent*2/divisions;
    const positions = [], indices = [], colors = [], uvs = [];
    for(let iz=0; iz<=divisions; iz++) for(let ix=0; ix<=divisions; ix++) {
      const x=-extent+ix*step, z=-extent+iz*step, y=heightAt(x,z);
      positions.push(x,y,z); const col=groundColor(x,z,y);colors.push(col.r,col.g,col.b,col.a);uvs.push(x*.11,z*.11);
    }
    for(let iz=0; iz<divisions; iz++) for(let ix=0; ix<divisions; ix++) {
      const a=iz*(divisions+1)+ix,b=a+1,d=a+divisions+1,c=d+1;
      indices.push(a,d,c,a,c,b);
    }
    const vd=new B.VertexData();vd.positions=positions;vd.indices=indices;vd.colors=colors;vd.uvs=uvs;
    const normals=[];B.VertexData.ComputeNormals(positions,indices,normals);vd.normals=normals;vd.applyToMesh(mesh,true);
    mesh.material=mat.grass;mesh.receiveShadows=true;mesh.isPickable=false;
    return mesh;
  }
  const terrain=createTerrain();
  const sea = B.MeshBuilder.CreateGround('open-ocean', { width: 600, height: 600, subdivisions: 2 }, scene);
  sea.position.y=-3.2;
  const seaMat=new B.PBRMaterial('deep-blue-water',scene);seaMat.albedoColor=C('#347e96');seaMat.roughness=.17;seaMat.metallic=.14;seaMat.alpha=.84;sea.material=seaMat;sea.isPickable=false;
  const sky = B.MeshBuilder.CreateSphere('atmosphere-dome', { diameter: 430, segments: 24, sideOrientation: B.Mesh.BACKSIDE }, scene);
  const skyMat=new B.StandardMaterial('sky-atmosphere',scene);skyMat.backFaceCulling=false;skyMat.disableLighting=true;skyMat.emissiveColor=C('#92cbd5');skyMat.alpha=.22;sky.material=skyMat;sky.isPickable=false;

  function ribbon(name, points, width, materialRef) {
    const positions=[],indices=[];
    for(let i=0;i<points.length;i++) {
      const p=points[i], prev=points[Math.max(0,i-1)], next=points[Math.min(points.length-1,i+1)];
      const dx=next.x-prev.x,dz=next.z-prev.z,len=Math.hypot(dx,dz)||1,ox=-dz/len*width*.5,oz=dx/len*width*.5;
      positions.push(p.x+ox,heightAt(p.x+ox,p.z+oz)+.045,p.z+oz,p.x-ox,heightAt(p.x-ox,p.z-oz)+.045,p.z-oz);
      if(i<points.length-1){const a=i*2,b=a+1,c=a+3,d=a+2;indices.push(a,d,c,a,c,b);}
    }
    const mesh=new B.Mesh(name,scene),vd=new B.VertexData();vd.positions=positions;vd.indices=indices;const normals=[];B.VertexData.ComputeNormals(positions,indices,normals);vd.normals=normals;vd.applyToMesh(mesh,true);mesh.material=materialRef;mesh.isPickable=false;return mesh;
  }
  const trails=[
    [[0,0],[2,5],[7,9],[14,10],[20,6]],
    [[0,0],[-5,4],[-10,8],[-16,7],[-21,1]],
    [[0,0],[-5,-3],[-11,-8],[-17,-13],[-23,-17]],
    [[1,-1],[2,-7],[1,-14],[3,-21]],
    [[0,2],[0,10],[-1,19],[0,28]],
  ];
  trails.forEach((line,i)=>ribbon('meandering-island-trail-'+i,line.map(p=>({x:p[0],z:p[1]})),i===4?1.9:1.55,mat.path));

  function shadow(mesh) { mesh.receiveShadows=true; if(mesh.getTotalVertices()>0) shadows.addShadowCaster(mesh); return mesh; }
  const trunkProto=B.MeshBuilder.CreateCylinder('tree-trunk-prototype',{height:1.45,diameterTop:.23,diameterBottom:.38,tessellation:10},scene);trunkProto.material=mat.bark;trunkProto.isVisible=false;
  const canopyProtos=[mat.leaf1,mat.leaf2,mat.leaf3].map((leaf,i)=>{const source=B.MeshBuilder.CreateSphere('canopy-prototype-'+i,{diameter:1,segments:14},scene);source.material=leaf;source.isVisible=false;return source;});
  function tree(x,z,scale=1,variant=0) {
    if(Math.hypot(x,z)>41)return;
    const y=heightAt(x,z), trunk=trunkProto.createInstance('cedar-trunk');trunk.position.set(x,y+.73*scale,z);trunk.scaling.set(scale,scale,scale);trunk.isPickable=false;
    const canopyProto=canopyProtos[variant%3];
    const bunches=[[-.25,1.8,0,.84,.94,.83],[.28,2.03,.03,.76,.88,.77],[0,2.36,-.08,.72,.76,.74],[-.08,2.18,.36,.61,.66,.57]];
    for(const [ox,oy,oz,sx,sy,sz] of bunches){const crown=canopyProto.createInstance('cedar-crown');crown.position.set(x+ox*scale,y+oy*scale,z+oz*scale);crown.scaling.set(sx*scale,sy*scale,sz*scale);crown.isPickable=false;}
  }
  const random=(()=>{let s=984723;return()=>{s=(s*1664525+1013904223)>>>0;return s/4294967296;};})();
  function nearTrail(x,z){return Math.hypot(x,z)<5.5||Math.hypot(x-11,z-8)<3.4||Math.hypot(x+15,z-7)<3.2||Math.hypot(x+20,z+13)<3.4||Math.hypot(x,z+14)<3;}
  for(let i=0;i<126;i++){const a=random()*Math.PI*2,r=9+random()*20;let x=Math.cos(a)*r,z=Math.sin(a)*r;if(nearTrail(x,z)){x+=6;z-=4;}tree(x,z,.72+random()*.7,Math.floor(random()*3));}
  for(let i=0;i<25;i++){const a=i/25*Math.PI*2;tree(Math.cos(a)*31,Math.sin(a)*31,1.05+(i%3)*.2,i%3);}

  function box(name,parent,position,size,matRef) {
    const m=B.MeshBuilder.CreateBox(name,{width:size[0],height:size[1],depth:size[2]},scene);m.position.copyFrom(position);if(parent)m.parent=parent;m.material=matRef;m.isPickable=false;return m;
  }
  function roofMesh(name,parent,w,h,d,wallY,roofMat) {
    const x=w*.54,y=wallY,z=d*.54,ridge=wallY+h*.44;
    const p=[-x,y,-z, x,y,-z, 0,ridge,-z, -x,y,z, x,y,z, 0,ridge,z];
    const indices=[0,2,5,0,5,3,2,1,4,2,4,5,0,3,4,0,4,1];
    const n=[];B.VertexData.ComputeNormals(p,indices,n);const vd=new B.VertexData();vd.positions=p;vd.indices=indices;vd.normals=n;
    const mesh=new B.Mesh(name,scene);vd.applyToMesh(mesh);mesh.parent=parent;mesh.material=roofMat;mesh.isPickable=false;return mesh;
  }
  function house(x,z,scale=1,wallHex='#d7c19a',roof=mat.roof) {
    const root=new B.TransformNode('pinewood-cottage',scene);root.position.set(x,heightAt(x,z),z);root.scaling.setAll(scale);
    box('stone-foundation',root,new B.Vector3(0,.16,0),[3.4,.32,2.75],material('foundation-'+x,'#74695a',.94));
    const wallMat=material('plaster-'+x,wallHex,.9);
    box('plaster-walls',root,new B.Vector3(0,1.65,0),[3.05,2.75,2.42],wallMat);
    roofMesh('pitched-roof',root,3.35,1.35,2.9,2.98,roof);
    box('front-door',root,new B.Vector3(0,.93,-1.25),[.65,1.65,.1],mat.door);
    box('door-lintel',root,new B.Vector3(0,1.82,-1.32),[.86,.13,.13],mat.wood);
    for(const side of [-1,1])for(const level of [1.25,2.25]){
      box('glazed-window',root,new B.Vector3(side*.88,level,-1.255),[.55,.5,.095],mat.glass);
      box('window-mullion-v',root,new B.Vector3(side*.88,level,-1.32),[.045,.52,.045],mat.wood);
      box('window-sill',root,new B.Vector3(side*.88,level-.27,-1.32),[.65,.075,.1],mat.wood);
    }
    box('chimney',root,new B.Vector3(.92,3.45,.32),[.43,.95,.48],mat.bark);
    const roofTip=box('eave-beam',root,new B.Vector3(0,2.97,-1.43),[3.65,.12,.13],mat.wood);
    [roofTip].forEach(shadow);return root;
  }
  house(6,4,1.06,'#dbbf91',mat.roofBlue);house(10,8,.87,'#d7caa9',mat.roof);house(-7,8,1,'#d1bd9d',mat.roofBlue);house(-12,6,.82,'#bf9d7c',mat.roof);house(17,-6,.9,'#dfc79e',mat.roof);

  function lighthouse(x,z){
    const y=heightAt(x,z),root=new B.TransformNode('northwatch-lighthouse',scene);root.position.set(x,y,z);
    const tower=B.MeshBuilder.CreateCylinder('chalk-lighthouse',{height:9.4,diameterTop:1.28,diameterBottom:2.05,tessellation:24},scene);tower.position.y=4.7;tower.material=material('salt-white-plaster','#eee4cc',.78);tower.parent=root;shadow(tower);
    for(let k=0;k<4;k++){const band=B.MeshBuilder.CreateCylinder('vermilion-painted-band',{height:.88,diameterTop:1.88-k*.12,diameterBottom:1.98-k*.12,tessellation:24},scene);band.position.y=1.3+k*2.18;band.material=material('lighthouse-red-'+k,'#ae5546',.73);band.parent=root;}
    const lantern=B.MeshBuilder.CreateCylinder('lantern-gallery',{height:.5,diameter:1.7,tessellation:20},scene);lantern.position.y=9.65;lantern.material=mat.roofBlue;lantern.parent=root;
    const glass=B.MeshBuilder.CreateCylinder('glass-room',{height:1.05,diameter:1.25,tessellation:20},scene);glass.position.y=10.35;glass.material=mat.glass;glass.parent=root;
    const cap=B.MeshBuilder.CreateCylinder('copper-lantern-cap',{height:.65,diameterTop:.25,diameterBottom:1.55,tessellation:20},scene);cap.position.y=11.15;cap.material=mat.roof;cap.parent=root;
    const lamp=new B.PointLight('beacon-light',new B.Vector3(x,y+10.35,z),scene);lamp.diffuse=C('#ffe7a6');lamp.intensity=1.8;lamp.range=48;
    const beam=B.MeshBuilder.CreateCylinder('lighthouse-beam',{height:28,diameterTop:1,diameterBottom:3.5,tessellation:20},scene);beam.position.set(x,y+10.2,z+13);beam.rotation.x=Math.PI/2;const beamMat=new B.StandardMaterial('soft-beacon',scene);beamMat.emissiveColor=C('#ffe3a0');beamMat.alpha=.075;beamMat.disableLighting=true;beam.material=beamMat;beam.isPickable=false;
    return root;
  }
  lighthouse(-22,-14);

  function dock(){
    const x=0,z=30,y=heightAt(x,z)+.15;
    for(let i=0;i<8;i++){box('dock-plank',null,new B.Vector3(x,y,z+i*.72),[3.8,.17,.63],mat.wood);}
    for(const side of [-1,1])for(let i=0;i<4;i++){const pil=B.MeshBuilder.CreateCylinder('dock-pile',{height:1.6,diameterTop:.18,diameterBottom:.31,tessellation:8},scene);pil.position.set(side*1.53,y-.55,z+i*1.38);pil.material=mat.bark;}
    for(const side of [-1,1]){const rail=box('dock-rail',null,new B.Vector3(side*1.72,y+.55,z+1.2),[.11,.12,2.5],mat.wood);rail.rotation.x=.03;}
  }
  dock();

  function mountain(x,z,r,h,hex){
    const y=heightAt(x,z);const m=B.MeshBuilder.CreateCylinder('granite-ridge',{height:h,diameterTop:.4,diameterBottom:r*2,tessellation:18,subdivisions:8},scene);m.position.set(x,y+h*.48,z);m.material=material('mountain-stone-'+x,hex,.98);m.isPickable=false;shadows.addShadowCaster(m);
    const snowcap=B.MeshBuilder.CreateCylinder('high-altitude-snow',{height:h*.28,diameterTop:.2,diameterBottom:r*.65,tessellation:16},scene);snowcap.position.set(x,y+h*.83,z);snowcap.material=mat.snow;snowcap.isPickable=false;
  }
  mountain(-23,12,9,15,'#738780');mountain(23,-13,10,18,'#6d8280');mountain(7,25,8,14,'#788b82');mountain(-31,-2,6,10,'#7d887e');

  function bridge(){
    const x=0,z=28.2,y=heightAt(x,z)+.23;
    for(let i=-2;i<=2;i++)box('bridge-deck',null,new B.Vector3(i*.53,y,z),[.48,.19,3.2],mat.wood);
    for(const side of [-1,1]){
      for(const i of [-1.4,1.4]){const post=B.MeshBuilder.CreateCylinder('bridge-post',{height:1.1,diameter:.16,tessellation:8},scene);post.position.set(side*1.35,y+.55,z+i);post.material=mat.bark;}
      const rail=box('bridge-handrail',null,new B.Vector3(side*1.35,y+1.08,z),[.14,.13,3.1],mat.wood);
    }
  }
  bridge();

  // Traveler: rounded, articulated mesh-built adventurer with a walking gait.
  const hero=new B.TransformNode('island-wayfinder',scene);hero.position.set(0,heightAt(0,0),0);
  function sphere(name,parent,pos,scale,matRef,segments=16){const m=B.MeshBuilder.CreateSphere(name,{diameter:1,segments},scene);m.parent=parent;m.position.set(pos[0],pos[1],pos[2]);m.scaling.set(scale[0],scale[1],scale[2]);m.material=matRef;m.isPickable=false;return m;}
  const torso=sphere('woven-travel-coat',hero,[0,1.2,0],[.67,.98,.45],mat.cloth,22);
  sphere('leather-belt',hero,[0,.82,.015],[.69,.14,.47],mat.leather,18);
  sphere('traveler-head',hero,[0,2.14,.025],[.42,.51,.4],mat.skin,20);
  sphere('swept-auburn-hair',hero,[0,2.38,-.025],[.44,.31,.43],mat.hair,18);
  sphere('backpack',hero,[0,1.28,-.34],[.43,.54,.23],mat.leather,16);
  sphere('nose',hero,[0,2.12,.23],[.09,.11,.1],mat.skin,12);
  for(const x of [-.115,.115])sphere('traveler-eye',hero,[x,2.2,.205],[.042,.052,.027],material('ink-eye-'+x,'#243139',.3),10);
  const arms=[],legs=[];
  for(const side of [-1,1]){
    const pivot=new B.TransformNode('arm-swing',scene);pivot.parent=hero;pivot.position.set(side*.38,1.57,0);arms.push(pivot);
    sphere('sleeve',pivot,[0,-.32,0],[.24,.53,.25],mat.cloth,14);
    sphere('hand',pivot,[0,-.66,.035],[.16,.17,.15],mat.skin,12);
    const legPivot=new B.TransformNode('leg-swing',scene);legPivot.parent=hero;legPivot.position.set(side*.18,.65,0);legs.push(legPivot);
    sphere('trouser-leg',legPivot,[0,-.34,0],[.25,.57,.29],mat.trousers,14);
    sphere('trail-boot',legPivot,[0,-.62,.1],[.29,.16,.42],mat.leather,12);
  }
  hero.getChildMeshes().forEach(m=>{m.receiveShadows=true;shadows.addShadowCaster(m);});

  // Mode objects are shared island assets; each minigame gives the same island a new purpose.
  const STAR_POS=[[9,5],[15,10],[-8,8],[-14,2],[3,-13],[20,8],[-20,-8],[-25,-18]];
  const RACE_POS=[[4,7],[13,13],[21,6],[17,-8],[3,-14],[-12,-11],[-21,-4],[-22,-15]];
  const RELIC_POS=[[10,3],[18,-5],[-8,10],[-18,-1],[7,-19]];
  const TARGET_POS=[[0,21],[9,24],[-9,24],[18,18],[-18,17]];
  const stars=[],gates=[],relics=[],targets=[];
  const crystalMat=new B.PBRMaterial('luminous-starlight',scene);crystalMat.albedoColor=C('#7df4f2');crystalMat.emissiveColor=C('#1d777f');crystalMat.metallic=.18;crystalMat.roughness=.24;
  const relicMat=material('carved-amber-relic','#d5a64f',.35,.42);
  function crystalAt(x,z){const m=B.MeshBuilder.CreatePolyhedron('falling-star-shard',{type:1,size:.56},scene);m.position.set(x,heightAt(x,z)+1.5,z);m.material=crystalMat;m.isPickable=false;shadows.addShadowCaster(m);return m;}
  STAR_POS.forEach(p=>stars.push(crystalAt(p[0],p[1])));
  const gateMat=new B.StandardMaterial('sky-gate-light',scene);gateMat.emissiveColor=C('#74e7f1');gateMat.diffuseColor=C('#74e7f1');gateMat.alpha=.93;
  RACE_POS.forEach((p,i)=>{const m=B.MeshBuilder.CreateTorus('sky-race-gate',{diameter:3.15,thickness:.14,tessellation:28},scene);m.position.set(p[0],heightAt(p[0],p[1])+2.55,p[1]);m.rotation.x=Math.PI/2;m.material=gateMat;m.isPickable=false;gates.push(m);});
  RELIC_POS.forEach((p,i)=>{const root=new B.TransformNode('buried-relic-'+i,scene);root.position.set(p[0],heightAt(p[0],p[1])+.22,p[1]);const chest=box('ancient-stone-slab',root,new B.Vector3(0,.14,0),[.85,.38,.64],mat.wood);const gem=B.MeshBuilder.CreatePolyhedron('relic-gem',{type:1,size:.38},scene);gem.parent=root;gem.position.y=.62;gem.material=relicMat;relics.push(root);});
  const targetRingMat=new B.StandardMaterial('archery-rings',scene);targetRingMat.emissiveColor=C('#eae3d0');targetRingMat.diffuseColor=C('#eee8d5');
  const targetRed=material('target-crimson','#c95543',.88);const targetGold=material('center-gold','#f0c768',.72);
  TARGET_POS.forEach((p,i)=>{
    const y=heightAt(p[0],p[1]);const root=new B.TransformNode('woodland-target-'+i,scene);root.position.set(p[0],y,p[1]);
    const board=box('target-backboard',root,new B.Vector3(0,1.82,0),[2.3,2.3,.2],mat.wood);board.metadata={targetIndex:i};
    for(const [d,m] of [[1.55,targetRingMat],[1.05,targetRed],[.54,targetGold]]){const ring=B.MeshBuilder.CreateTorus('painted-bullseye',{diameter:d,thickness:.13,tessellation:24},scene);ring.parent=root;ring.position.set(0,1.82,.14);ring.rotation.x=Math.PI/2;ring.material=m;ring.metadata={targetIndex:i};}
    const post=B.MeshBuilder.CreateCylinder('target-post',{height:2,diameter:.13,tessellation:8},scene);post.parent=root;post.position.set(0,.82,0);post.material=mat.bark;targets.push(root);
  });
  stars.forEach(m=>m.setEnabled(false));gates.forEach(m=>m.setEnabled(false));relics.forEach(m=>m.setEnabled(false));targets.forEach(m=>m.setEnabled(false));

  const modes={
    adventure:{title:'THE LOST CONSTELLATION',objective:'Find the fallen star-shards',action:'PING',limit:0},
    race:{title:'SKYBRIDGE SPRINT',objective:'Fly through every glowing gate',action:'DASH',limit:90},
    relics:{title:'RELIC RALLY',objective:'Recover all five ancient relics',action:'PING',limit:100},
    archery:{title:'WILDFIRE ARCHERY',objective:'Hit five targets · swipe to aim',action:'FIRE',limit:90}
  };
  const ui={home:document.getElementById('home'),hud:document.getElementById('hud'),touch:document.getElementById('touch-hud'),mode:document.getElementById('mode-name'),objective:document.getElementById('objective'),objectiveLabel:document.getElementById('objective-label'),progress:document.getElementById('progress'),action:document.getElementById('action-label'),actionIcon:document.getElementById('action-icon'),toast:document.getElementById('toast'),result:document.getElementById('result'),resultTitle:document.getElementById('result-title'),resultCopy:document.getElementById('result-copy'),resultTag:document.getElementById('result-tag')};
  let currentMode='home',started=false,complete=false,elapsed=0,timeLeft=0,gateIndex=0,shotScore=0,dash=0,ping=0,jumpV=0,grounded=true,walkPhase=0,toastTimer=0;
  let foundStars=new Set(),foundRelics=new Set(),foundTargets=new Set();
  const move={x:0,y:0};
  const best={race:Number(localStorage.getItem('aw_best_race')||0),relics:Number(localStorage.getItem('aw_best_relics')||0),archery:Number(localStorage.getItem('aw_best_archery')||0)};
  function toast(text){ui.toast.textContent=text;ui.toast.classList.remove('hidden');toastTimer=3.2;}
  function showHome(){currentMode='home';complete=false;ui.home.classList.remove('hidden');ui.hud.classList.add('hidden');ui.touch.classList.add('hidden');ui.result.classList.add('hidden');move.x=move.y=0;stars.forEach(m=>m.setEnabled(false));gates.forEach(m=>m.setEnabled(false));relics.forEach(m=>m.setEnabled(false));targets.forEach(m=>m.setEnabled(false));}
  function startMode(name){
    currentMode=name;complete=false;started=true;elapsed=0;timeLeft=modes[name].limit;gateIndex=0;shotScore=0;foundStars=new Set();foundRelics=new Set();foundTargets=new Set();dash=0;ping=0;
    hero.position.set(0,heightAt(0,0),0);hero.rotation.y=0;camera.alpha=Math.PI;camera.beta=1.18;camera.radius=13.5;camera.target.set(0,1.3,0);
    stars.forEach(m=>m.setEnabled(name==='adventure'));relics.forEach(m=>m.setEnabled(name==='relics'));gates.forEach((m,i)=>m.setEnabled(name==='race'&&i===0));targets.forEach((m,i)=>m.setEnabled(name==='archery'));
    ui.home.classList.add('hidden');ui.hud.classList.remove('hidden');ui.touch.classList.remove('hidden');ui.result.classList.add('hidden');ui.mode.textContent=modes[name].title;ui.objective.textContent=modes[name].objective;ui.action.textContent=modes[name].action;
    ui.actionIcon.textContent=name==='archery'?'➶':name==='race'?'ϟ':'⌖';
    ui.objectiveLabel.textContent=name==='adventure'?'ISLAND QUEST':name==='race'?'TIME TRIAL':name==='relics'?'TREASURE HUNT':'RANGE CHALLENGE';
    toast(name==='adventure'?'The night sky has lost its map. Find every shard.':name==='race'?'Eight gates. One run. Keep your eyes up.':name==='relics'?'A buried map points to five forgotten treasures.':'Drag to turn, then loose an arrow.');
  }
  document.querySelectorAll('.mode-card').forEach(button=>button.addEventListener('click',()=>startMode(button.dataset.mode)));
  document.getElementById('games-button').addEventListener('click',showHome);
  document.getElementById('result-home').addEventListener('click',showHome);

  const stick=document.getElementById('stick'),knob=document.getElementById('stick-knob');let stickId=null;
  function setStick(e){const r=stick.getBoundingClientRect(),cx=r.left+r.width/2,cy=r.top+r.height/2,limit=r.width*.31;let dx=e.clientX-cx,dy=e.clientY-cy;const len=Math.hypot(dx,dy);if(len>limit){dx*=limit/len;dy*=limit/len;}knob.style.transform=`translate(${dx}px,${dy}px)`;move.x=dx/limit;move.y=-dy/limit;}
  stick.addEventListener('pointerdown',e=>{stickId=e.pointerId;stick.setPointerCapture(stickId);setStick(e);e.preventDefault();});
  stick.addEventListener('pointermove',e=>{if(e.pointerId===stickId)setStick(e);});
  const resetStick=()=>{stickId=null;knob.style.transform='translate(0,0)';move.x=move.y=0;};
  stick.addEventListener('pointerup',resetStick);stick.addEventListener('pointercancel',resetStick);
  document.getElementById('jump-button').addEventListener('pointerdown',e=>{e.preventDefault();if(grounded){jumpV=7.2;grounded=false;}});
  document.getElementById('action-button').addEventListener('pointerdown',e=>{e.preventDefault();useAction();});
  function useAction(){
    if(currentMode==='race'){dash=1.2;toast('Wind dash!');return;}
    if(currentMode==='archery'){shoot();return;}
    ping=4;toast(currentMode==='relics'?'A soft chime points toward a relic.':'Starlight answers the call.');
  }
  document.addEventListener('keydown',e=>{
    if(e.code==='Space'){e.preventDefault();if(grounded){jumpV=7.2;grounded=false;}}
    if(e.code==='KeyE')useAction();if(e.code==='Escape')showHome();
  });
  function finish(title,copy,tag='ADVENTURE COMPLETE'){complete=true;move.x=move.y=0;ui.resultTitle.textContent=title;ui.resultCopy.textContent=copy;ui.resultTag.textContent=tag;ui.result.classList.remove('hidden');}
  function updateHud(){
    if(currentMode==='adventure'){ui.progress.textContent=foundStars.size===8?'RETURN TO LIGHTHOUSE':`${foundStars.size} / 8 SHARDS`;}
    else if(currentMode==='race')ui.progress.textContent=`${gateIndex} / 8 GATES  ·  ${Math.ceil(timeLeft)}s`;
    else if(currentMode==='relics')ui.progress.textContent=`${foundRelics.size} / 5 RELICS  ·  ${Math.ceil(timeLeft)}s`;
    else if(currentMode==='archery')ui.progress.textContent=`${shotScore} / 5 HITS  ·  ${Math.ceil(timeLeft)}s`;
  }
  function collect(objects,set,index,label){set.add(index);objects[index].setEnabled(false);toast(`${label} recovered · ${set.size}/${objects.length}`);}
  function shoot(){
    const yaw=hero.rotation.y,fx=Math.sin(yaw),fz=Math.cos(yaw);let bestHit=null,bestAlong=1e6;
    TARGET_POS.forEach((p,i)=>{if(foundTargets.has(i))return;const vx=p[0]-hero.position.x,vz=p[1]-hero.position.z,along=vx*fx+vz*fz,across=Math.abs(vx*fz-vz*fx);if(along>0&&along<32&&across<1.6&&along<bestAlong){bestAlong=along;bestHit=i;}});
    spawnArrow(fx,fz);
    if(bestHit!==null){collect(targets,foundTargets,bestHit,'Bullseye');shotScore++;if(shotScore>best.archery){best.archery=shotScore;localStorage.setItem('aw_best_archery',String(best.archery));}if(shotScore>=5)finish('Master of the Wildwood','Five clean shots. Your name is carved beside the old range.','WILDFIRE ARCHERY · PERFECT SCORE');}
    else toast('Arrow loosed · turn a little and try again.');
  }
  function spawnArrow(fx,fz){
    const arrow=B.MeshBuilder.CreateCylinder('flight-arrow',{height:1.15,diameterTop:.035,diameterBottom:.05,tessellation:8},scene);arrow.material=mat.wood;arrow.position.copyFrom(hero.position).addInPlace(new B.Vector3(fx*.6,1.55,fz*.6));arrow.rotation.x=Math.PI/2;arrow.rotation.y=hero.rotation.y;const feather=B.MeshBuilder.CreateSphere('arrowhead',{diameter:.13,segments:8},scene);feather.parent=arrow;feather.position.y=.58;feather.material=mat.gold;setTimeout(()=>{arrow.dispose();},1000);
  }
  function updateGame(dt){
    if(!started||currentMode==='home'||complete)return;
    elapsed+=dt;if(toastTimer>0){toastTimer-=dt;if(toastTimer<=0)ui.toast.classList.add('hidden');}
    if(dash>0)dash-=dt;if(ping>0)ping-=dt;
    const alpha=camera.alpha,forward=new B.Vector3(-Math.sin(alpha),0,-Math.cos(alpha)),right=new B.Vector3(-Math.cos(alpha),0,Math.sin(alpha));
    const direction=forward.scale(move.y).add(right.scale(move.x));const mag=Math.min(1,direction.length());
    if(mag>.06){direction.normalize();const speed=(dash>0?12.5:7.1)*mag;hero.position.x+=direction.x*speed*dt;hero.position.z+=direction.z*speed*dt;hero.rotation.y=Math.atan2(direction.x,direction.z);walkPhase+=dt*10*mag;}
    const radius=Math.hypot(hero.position.x,hero.position.z);if(radius>40){hero.position.x*=40/radius;hero.position.z*=40/radius;}
    if(!grounded){jumpV-=17*dt;hero.position.y+=jumpV*dt;const floor=heightAt(hero.position.x,hero.position.z);if(hero.position.y<=floor){hero.position.y=floor;jumpV=0;grounded=true;}}
    else hero.position.y=heightAt(hero.position.x,hero.position.z);
    const walking=mag>.06, bob=walking?Math.abs(Math.sin(walkPhase))*.055:0;torso.position.y=1.2+bob;
    arms.forEach((p,i)=>p.rotation.x=walking?Math.sin(walkPhase+i*Math.PI)*.47:0);legs.forEach((p,i)=>p.rotation.x=walking?Math.sin(walkPhase+i*Math.PI)*.58:0);
    camera.target.set(hero.position.x,hero.position.y+1.25+bob,hero.position.z);
    stars.forEach((m,i)=>{if(m.isEnabled()){m.rotation.y+=dt*1.1;m.position.y=heightAt(STAR_POS[i][0],STAR_POS[i][1])+1.5+Math.sin(elapsed*2.4+i)*.2;}});
    gates.forEach((m,i)=>{if(m.isEnabled()){m.rotation.y+=dt*.2;m.scaling.setAll(1+Math.sin(elapsed*2+i)*.035);}});
    relics.forEach((r,i)=>{if(r.isEnabled())r.rotation.y=Math.sin(elapsed+i)*.12;});
    if(currentMode==='adventure'){
      STAR_POS.forEach((p,i)=>{if(!foundStars.has(i)&&Math.hypot(hero.position.x-p[0],hero.position.z-p[1])<1.6)collect(stars,foundStars,i,'Star-shard');});
      if(foundStars.size===8&&Math.hypot(hero.position.x+22,hero.position.z+14)<4.2)finish('The sky remembers','You restored the constellation. Aetherwild shines through the night.','THE LOST CONSTELLATION');
    } else if(currentMode==='race'){
      timeLeft-=dt;const p=RACE_POS[gateIndex];if(p&&Math.hypot(hero.position.x-p[0],hero.position.z-p[1])<2.55){gates[gateIndex].setEnabled(false);gateIndex++;if(gateIndex<RACE_POS.length)gates[gateIndex].setEnabled(true);else{const secs=90-timeLeft;if(!best.race||secs<best.race){best.race=secs;localStorage.setItem('aw_best_race',String(secs));}finish('A perfect island run',`All eight sky-gates crossed in ${Math.ceil(secs)} seconds.`,'SKYBRIDGE SPRINT · COURSE COMPLETE');}}
      if(timeLeft<=0&&!complete)finish('The sun slipped away',`You reached ${gateIndex} of eight gates. The island will be waiting.`,'SKYBRIDGE SPRINT');
    } else if(currentMode==='relics'){
      timeLeft-=dt;RELIC_POS.forEach((p,i)=>{if(!foundRelics.has(i)&&Math.hypot(hero.position.x-p[0],hero.position.z-p[1])<1.8)collect(relics,foundRelics,i,'Ancient relic');});
      if(foundRelics.size===5){best.relics=5;localStorage.setItem('aw_best_relics','5');finish('The map is yours','Every forgotten treasure has been brought back to the light.','RELIC RALLY · ALL FOUND');}
      if(timeLeft<=0&&!complete)finish('The map has faded',`You recovered ${foundRelics.size} of five relics.`,'RELIC RALLY');
    } else if(currentMode==='archery'){
      timeLeft-=dt;if(timeLeft<=0&&!complete)finish('Range closed',`Final score: ${shotScore} out of five.`,'WILDFIRE ARCHERY');
    }
    updateHud();
  }
  function drawPing(){
    if(ping<=0)return;let points=currentMode==='adventure'?STAR_POS:RELIC_POS,found=currentMode==='adventure'?foundStars:foundRelics;let nearest=null,distance=1e9;
    points.forEach((p,i)=>{if(found.has(i))return;const d=Math.hypot(hero.position.x-p[0],hero.position.z-p[1]);if(d<distance){distance=d;nearest=p;}});
    if(!nearest)return;const a=elapsed*3;pingRing.position.set(nearest[0],heightAt(nearest[0],nearest[1])+.45+Math.sin(a)*.15,nearest[1]);pingRing.scaling.setAll(1+Math.sin(a)*.14);pingRing.setEnabled(true);
  }
  const pingRing=B.MeshBuilder.CreateTorus('directional-ping',{diameter:2.25,thickness:.11,tessellation:24},scene);pingRing.rotation.x=Math.PI/2;const pingMat=new B.StandardMaterial('ping-aura',scene);pingMat.emissiveColor=C('#b5fff5');pingMat.alpha=.65;pingRing.material=pingMat;pingRing.setEnabled(false);pingRing.isPickable=false;

  function updateArcheryTargets(){
    targets.forEach((target,i)=>{if(currentMode==='archery'&&!foundTargets.has(i))target.setEnabled(true);else target.setEnabled(false);});
  }
  // Keep pickups and landmarks gently alive even while the game-selection panel is open.
  let ambient=0;
  engine.runRenderLoop(()=>{
    const dt=Math.min(engine.getDeltaTime()/1000,.05);ambient+=dt;
    sea.position.y=-3.24+Math.sin(ambient*.42)*.045;seaMat.albedoColor.set(.16+Math.sin(ambient*.18)*.015,.39,.48);
    updateGame(dt);drawPing();updateArcheryTargets();scene.render();
  });
  window.addEventListener('resize',()=>engine.resize());
  window.addEventListener('contextmenu',e=>e.preventDefault());
  window.addEventListener('keydown',e=>{if(e.code==='KeyW'||e.code==='ArrowUp')move.y=1;if(e.code==='KeyS'||e.code==='ArrowDown')move.y=-1;if(e.code==='KeyA'||e.code==='ArrowLeft')move.x=-1;if(e.code==='KeyD'||e.code==='ArrowRight')move.x=1;});
  window.addEventListener('keyup',e=>{if(['KeyW','ArrowUp','KeyS','ArrowDown'].includes(e.code))move.y=0;if(['KeyA','ArrowLeft','KeyD','ArrowRight'].includes(e.code))move.x=0;});

  // The HTML shell appears as soon as the first frame renders; WebGL context stays fully local.
  setTimeout(()=>{const l=document.getElementById('loading');l.classList.add('done');setTimeout(()=>l.remove(),800);},900);
  window.Aetherwild={menu:showHome,resize:()=>engine.resize()};
})();
