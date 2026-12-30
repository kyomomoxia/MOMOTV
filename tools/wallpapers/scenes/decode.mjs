import {NodeIO} from '@gltf-transform/core';import {ALL_EXTENSIONS} from '@gltf-transform/extensions';import draco from 'draco3d';
const io=new NodeIO().registerExtensions(ALL_EXTENSIONS).registerDependencies({'draco3d.decoder':await draco.createDecoderModule()});
for(const f of process.argv.slice(2)){const d=await io.read(f+'.glb');for(const e of d.getRoot().listExtensionsUsed())if(/draco/i.test(e.extensionName))e.dispose();await io.write(f+'-d.glb',d);console.log(f,d.getRoot().listAnimations().map(a=>a.getName()))}
