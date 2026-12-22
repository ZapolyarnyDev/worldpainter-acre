import { test } from 'node:test'
import assert from 'node:assert/strict'
import { join } from 'node:path'
import { tmpdir } from 'node:os'
import { spawnSync } from 'node:child_process'
import { mkdtempSync, rmSync, existsSync, writeFileSync, readFileSync, cpSync } from 'node:fs'
import { agents, guidance } from '../skills.mjs'

const source = process.env.WP_ACRE_PACKAGE

function fixture(t) {
    const dir = mkdtempSync(join(tmpdir(), 'wp-acre-install-'))
    const root = join(dir, '.wp-acre')
    const pkg = join(dir, 'package')
    cpSync(source, pkg, { recursive: true })
    t.after(() => rmSync(dir, { recursive: true, force: true }))
    function invoke(...args) {
        const env = {
            ...process.env, HOME: dir, USERPROFILE: dir, CODEX_HOME: join(dir, '.codex'),
            JAVA_TOOL_OPTIONS: '-Duser.home="' + dir + '"'
        }
        const probe = spawnSync(process.execPath, ['-p', 'require("os").homedir()'], { env, encoding: 'utf8' })
        assert.equal(probe.stdout.trim(), dir)
        return spawnSync(process.execPath, [join(pkg, 'index.mjs'), ...args], { encoding: 'utf8', env })
    }
    function run(...args) {
        const result = invoke(...args)
        assert.equal(result.status, 0, result.stderr)
        return result.stdout
    }
    return { pkg, root, run, invoke }
}

test('setup, CLI, update and removal preserve user sessions', t => {
    const { root, run } = fixture(t)
    run('setup', '--non-interactive')
    assert.ok(existsSync(join(root, 'bridge', 'wp-acre.js')))
    assert.equal(JSON.parse(run('doctor', '--json')).installed, true)
    const file = join(root, 'session-input.java')
    writeFileSync(file, '17')
    run('update', '--non-interactive')
    run('uninstall')
    assert.equal(readFileSync(file, 'utf8'), '17')
    assert.equal(existsSync(join(root, 'bin')), false)
})

test('corrupt archives are rejected before extraction', t => {
    const { root, pkg, invoke } = fixture(t)
    writeFileSync(join(pkg, 'wp-acre.tar'), 'invalid')
    const result = invoke('setup', '--non-interactive')
    assert.notEqual(result.status, 0)
    assert.match(result.stderr, /SHA-256/)
    assert.equal(existsSync(join(root, 'bin')), false)
})

test('user modifications survive failed update and removal', t => {
    const { root, invoke, run } = fixture(t)
    run('setup', '--non-interactive')
    const file = join(root, 'bridge', 'wp-acre.js')
    writeFileSync(file, 'custom')
    for (const action of ['update', 'uninstall']) assert.notEqual(invoke(action, '--non-interactive').status, 0)
    assert.equal(readFileSync(file, 'utf8'), 'custom')
})

test('skills are opt-in, named and scoped', () => {
    assert.deepEqual(agents(''), [])
    assert.deepEqual(agents('codex,claude,codex'), ['codex', 'claude'])
    assert.throws(() => agents('../data'))
    assert.match(guidance, /name: wp-acre/)
    assert.match(guidance, /wp-acre session open/)
})
