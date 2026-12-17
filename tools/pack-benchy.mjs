// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
// Optional offline conversion of the 40 indexed shell bands of the CC0 3DBenchy.
// Run with Node and the original LayerTrace 3dbenchy-detail.glb as the only argument.
import { readFileSync, writeFileSync } from 'node:fs'
import { createHash } from 'node:crypto'
import assert from 'node:assert/strict'

const glb = readFileSync(process.argv[2])
assert.equal(createHash('sha256').update(glb).digest('hex'),
  'ff0d649408c84b2fd2678a09a25cd5aabcd9501a4c02554ca848cdcf56848d77')
const length = glb.readUInt32LE(12)
const {accessors, bufferViews} = JSON.parse(glb.toString('utf8',20,20+length))
const start = i => 28+length+bufferViews[accessors[i].bufferView].byteOffset+accessors[i].byteOffset
const scale = 24/accessors[117].max[1]
const chunks = [Buffer.from('LTS1')]
for (let band=0; band<40; ++band) {
  const i = band*3
  const n = accessors[i].count, count = accessors[i+2].count
  assert(n<=65535 && accessors[i+1].count===n && accessors[i+2].componentType===5123 && count%3===0)
  const chunk = Buffer.alloc(8+n*12+count*2)
  chunk.writeUInt32LE(n)
  chunk.writeUInt32LE(count,4)
  for (let j=0; j<n; ++j) {
    const point = start(i)+j*12, normal = start(i+1)+j*12, out = 8+j*12
    // Rotate into print space, storing micrometers relative to (93,107,0).
    const position = [32-scale*glb.readFloatLE(point),18+scale*glb.readFloatLE(point+8),
                      24+scale*glb.readFloatLE(point+4)]
    const direction = [-glb.readFloatLE(normal),glb.readFloatLE(normal+8),glb.readFloatLE(normal+4)]
    for (let k=0; k<3; ++k) {
      chunk.writeUInt16LE(Math.round(position[k]*1000),out+2*k)
      chunk.writeInt16LE(Math.round(direction[k]*32767),out+6+2*k)
    }
  }
  for (let j=0; j<count; ++j) {
    const index = glb.readUInt16LE(start(i+2)+j*2)
    assert(index<n)
    chunk.writeUInt16LE(index,8+n*12+2*j)
  }
  chunks.push(chunk)
}
writeFileSync(new URL('../app/src/main/assets/3dbenchy-surface.bin',import.meta.url),Buffer.concat(chunks))
