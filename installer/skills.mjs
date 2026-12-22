import { homedir } from 'node:os'
import { join } from 'node:path'
import { existsSync, mkdirSync, readFileSync, writeFileSync, unlinkSync, rmdirSync, readdirSync } from 'node:fs'
import { createHash } from 'node:crypto'

export const targets = {
    codex: process.env.CODEX_HOME || join(homedir(), '.codex'),
    claude: join(homedir(), '.claude'),
    cursor: join(homedir(), '.cursor'),
    agents: join(homedir(), '.agents')
}

export const guidance = `---
name: wp-acre
description: Edit, render and inspect an open WorldPainter world through persistent local Java sessions. Use for WorldPainter terrain, biome, layer and map requests.
---

Run wp-acre doctor --json, then wp-acre connect --json and wp-acre world --json. If it is not on PATH use ~/.wp-acre/bin/wp-acre or ~/.wp-acre/bin/wp-acre.cmd on Windows.
If the bridge is offline, ask the user to open their map, choose Tools > Run script, select the script printed by doctor and authorize the connection. Never automate this approval.
When several editors are connected, select --pid. Never print tokens or read instance credentials.
Open a dedicated session with wp-acre session open --json. Pass --session UUID to each command. Use wp-acre session list or session use UUID to resume.
Commands operate with the editor user's full privileges. Only execute trusted task-related Java. Do not start subprocesses. Never overwrite user files or export without permission.
Use wp-acre inspect api --json and wp-acre inspect dimension for completions. Bindings include world, dimension, api and the host scripting context wp.
Use wp-acre exec --json with Java on stdin, or wp-acre run FILE --json for a UTF-8 snippet. Imports, variables and methods persist. Do not wrap code in main. Prefer api over raw Swing or dimension mutations.
Start with api.bounds() and api.region(0,0,64,64).stats() using valid coordinates. Coordinates are horizontal x,z in blocks. Choose a small area within existing tiles. Review height and water before editing.
Save a local checkpoint with var before = api.region(0,0,64,64).snapshot(); include extra layers in snapshot if needed.
Build landforms with api.circle(32,32,20).raise(12,Brush.radial(32,32,20)); or use .where((x,z)->x>12).mapHeight((x,z,h)->h+2).smooth(0.3). Use .terrain(Terrain.GRASS), .water(62), .biome(4), .layer(Frost.INSTANCE,1) and .whereHeight(64,85) as appropriate. Confirm biome IDs for the platform.
For a ridge use a custom brush such as Brush ridge = (x,z) -> Math.exp(-Math.pow((x-32)/8.0,2)); and apply it to a bounded selection. For reproducible noise use Brush.noise(44,16,2).
Render using api.render() or api.region(0,0,64,64).render(RenderMode.HEIGHT). Other modes are TERRAIN, SLOPE, BIOME and WATER. Use .renderLayer(Frost.INSTANCE) for a layer mask. Use wp-acre artifact UUID preview.png with an unused path and visually inspect before iterating.
Compare before.diff(). Use before.restore() or api.undo() and api.redo() for tracked changes. Errors can leave partial changes. Do not assume native API operations can be rolled back.
For long operations emit api.progress(50,"Halfway"); use exec --async, then result UUID --wait, events UUID or interrupt UUID. Interrupt is cooperative. Read history before retrying. session reset discards variables and local undo history, not world edits.
api.files().save("draft") creates a new .world in the session workspace. api.files().open("draft.world") and api.files().create("Island",17L,4,4,64,62) return detached APIs, not editor replacements. Use detached.files().export("export-name") only if requested.
A world or dimension change invalidates sessions. Close your own session after completion with wp-acre session close --session UUID. Only disconnect the entire editor when requested.
`

const hash = data => createHash('sha256').update(data).digest('hex')

export function agents(value) {
    const names = value === 'all' ? Object.keys(targets) : value.split(',').filter(Boolean)
    for (const name of names) if (!Object.hasOwn(targets, name)) throw new Error('Unknown agent: ' + name)
    return [...new Set(names)]
}

export function skill(name, previous, remove = false) {
    const dir = join(targets[name], 'skills', 'wp-acre')
    const path = join(dir, 'SKILL.md')
    if (existsSync(path) && hash(readFileSync(path)) !== previous) {
        console.warn('Keeping existing skill: ' + path)
        return previous
    }
    if (remove) {
        if (existsSync(path)) unlinkSync(path)
        if (existsSync(dir) && !readdirSync(dir).length) rmdirSync(dir)
        return
    }
    mkdirSync(dir, { recursive: true })
    writeFileSync(path, guidance)
    console.log('Skill: ' + path)
    return hash(guidance)
}
