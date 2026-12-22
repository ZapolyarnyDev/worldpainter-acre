import { createHash } from 'node:crypto'
import { existsSync, readFileSync, writeFileSync, mkdirSync, mkdtempSync, renameSync, rmSync, readdirSync, lstatSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { home, run, windows } from './platform.mjs'

const source = fileURLToPath(new URL('.', import.meta.url))
const parts = ['cli', 'bridge', 'bin']
const manifest = join(home, 'installation.json')
const metadata = JSON.parse(readFileSync(join(source, 'package.json'), 'utf8'))
export const version = metadata.version
const main = 'io.github.zapolyarnydev.acre.cli.WpAcre'

export function installed() {
    if (!existsSync(manifest)) return null
    const state = JSON.parse(readFileSync(manifest, 'utf8'))
    if (state.name !== 'wp-acre' || !state.files) throw new Error('Unrecognised installation')
    return state
}

export function save(state) {
    writeFileSync(manifest, JSON.stringify(state, null, 2), { mode: 0o600 })
}

function activeBridge() {
    const dir = join(home, 'instances')
    if (!existsSync(dir)) return false
    return readdirSync(dir).some(name => {
        if (!/^[1-9]\d*\.json$/.test(name)) return false
        try {
            process.kill(Number.parseInt(name, 10), 0)
            return true
        } catch (error) {
            return error.code === 'EPERM'
        }
    })
}

function digest(data) {
    return createHash('sha256').update(data).digest('hex')
}

function fingerprints(root) {
    const result = {}
    function visit(relative) {
        const path = join(root, relative)
        const entry = lstatSync(path)
        if (entry.isSymbolicLink()) throw new Error('Refusing to replace symlink: ' + path)
        if (entry.isDirectory()) {
            result[relative] = 'directory'
            for (const name of readdirSync(path).sort()) visit(join(relative, name))
        } else result[relative] = digest(readFileSync(path))
    }
    for (const part of parts) if (existsSync(join(root, part))) visit(part)
    return result
}

function checkReplace(state) {
    if (activeBridge()) throw new Error('Stop wp-acre in WorldPainter before updating or uninstalling')
    const files = fingerprints(home)
    for (const [file, hash] of Object.entries(files)) {
        if (state?.files[file] !== hash) throw new Error('Refusing to replace modified or unowned file: ' + join(home, file))
    }
}

async function archive(stage, download) {
    const expected = readFileSync(join(source, 'sha256'), 'utf8').trim()
    const file = join(source, 'wp-acre.tar')
    let data
    if (download || !existsSync(file)) {
        const url = 'https://github.com/ZapolyarnyDev/worldpainter-acre/releases/download/v' + version + '/wp-acre-' + version + '.tar'
        const response = await fetch(url, { signal: AbortSignal.timeout(60000) })
        if (!response.ok) throw new Error('Cannot fetch ' + url + ': ' + response.status)
        data = Buffer.from(await response.arrayBuffer())
    } else data = readFileSync(file)
    if (digest(data) !== expected) throw new Error('Archive SHA-256 mismatch')
    const payload = join(stage, 'payload.tar')
    writeFileSync(payload, data)
    run('tar', ['-xf', payload, '-C', stage])
    const unpacked = join(stage, 'wp-acre-' + version)
    for (const file of ['bridge/wp-acre.js', 'cli/lib/wp-acre-cli-' + version + '.jar', 'bridge/lib/wp-acre-bridge-' + version + '.jar']) {
        if (!existsSync(join(unpacked, file))) throw new Error('Incomplete distribution: ' + file)
    }
    return unpacked
}

function launchers(root, java) {
    const dir = join(root, 'bin')
    mkdirSync(dir)
    if (windows) {
        const command = '@echo off\r\n"' + java.replaceAll('%', '%%') + '" -Dfile.encoding=UTF-8 -cp "%~dp0..\\cli\\lib\\*" ' + main + ' %*\r\n'
        writeFileSync(join(dir, 'wp-acre.cmd'), command)
    } else {
        const command = "#!/bin/sh\nexec '" + java.replaceAll("'", "'\\''") +
            "' -Dfile.encoding=UTF-8 -cp \"$(dirname \"$0\")/../cli/lib/*\" " + main + ' "$@"\n'
        writeFileSync(join(dir, 'wp-acre'), command, { mode: 0o755 })
    }
}

export function cliArgs(args) {
    return ['-Dfile.encoding=UTF-8', '-cp', join(home, 'cli', 'lib', '*'), main, ...args]
}

export async function install(java, download) {
    mkdirSync(home, { recursive: true, mode: 0o700 })
    const old = installed()
    checkReplace(old)
    const stage = mkdtempSync(join(home, '.setup-'))
    const moves = []
    let cleanup = true
    try {
        const unpacked = await archive(stage, download)
        launchers(unpacked, java)
        const files = fingerprints(unpacked)
        const state = { name: 'wp-acre', version, skills: old?.skills || {}, path: old?.path || false, files }
        const move = (from, to) => {
            renameSync(from, to)
            moves.unshift([to, from])
        }
        checkReplace(old)
        for (const part of parts) {
            const target = join(home, part)
            if (existsSync(target)) move(target, join(stage, part))
            move(join(unpacked, part), target)
        }
        save(state)
        return state
    } catch (error) {
        cleanup = false
        for (const [from, to] of moves) renameSync(from, to)
        cleanup = true
        throw error
    } finally {
        if (cleanup) rmSync(stage, { recursive: true, force: true })
    }
}

export function uninstall(state) {
    checkReplace(state)
    for (const part of parts) rmSync(resolve(home, part), { recursive: true, force: true })
    rmSync(manifest)
}
