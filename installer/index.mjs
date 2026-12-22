#!/usr/bin/env node
import { existsSync } from 'node:fs'
import { join } from 'node:path'
import { spawnSync } from 'node:child_process'
import { parseArgs } from 'node:util'
import { createInterface } from 'node:readline/promises'
import { install, installed, save, uninstall, version, cliArgs } from './distribution.mjs'
import { agents, skill, targets } from './skills.mjs'
import { java, configurePath, worldPainter, home, bin, system, onPath } from './platform.mjs'

const [command = 'help', ...args] = process.argv.slice(2)

async function setup(update) {
    const { values } = parseArgs({ args, options: {
        'non-interactive': { type: 'boolean' },
        yes: { type: 'boolean', short: 'y' },
        path: { type: 'boolean' },
        download: { type: 'boolean' },
        skills: { type: 'string' }
    } })
    if (update && !installed()) throw new Error('Run npx wp-acre setup first')
    const executable = java()
    console.log('wp-acre ' + version + ' / ' + system + ' / ' + executable)
    console.log('WorldPainter: ' + (worldPainter() || 'not detected, open the editor manually'))
    let enablePath = values.path || values.yes
    let selected = values.skills
    if (process.stdin.isTTY && !values.yes && !values['non-interactive'] && !update) {
        const terminal = createInterface({ input: process.stdin, output: process.stdout })
        try {
            if (!enablePath && !onPath()) enablePath = /^y(es)?$/i.test(await terminal.question('Add wp-acre to user PATH? [y/N] '))
            if (selected === undefined) {
                const detected = Object.keys(targets).filter(key => existsSync(targets[key]))
                console.log('Detected agents: ' + (detected.join(', ') || 'none'))
                selected = (await terminal.question('Install skills (codex,claude,cursor,agents or all; blank skips): ')).trim()
            }
        } finally {
            terminal.close()
        }
    }
    const names = agents(selected || '')
    const state = await install(executable, values.download)
    if (enablePath && !state.path && !onPath()) {
        configurePath(true)
        state.path = true
        save(state)
    }
    for (const name of new Set([...Object.keys(state.skills), ...names])) {
        state.skills[name] = skill(name, state.skills[name])
        save(state)
    }
    console.log('Installed in ' + home)
    console.log('Open a world, then Tools > Run script... > ' + join(home, 'bridge', 'wp-acre.js'))
    console.log('Allow only trusted local agents. Java runs with your full account permissions.')
    console.log('CLI directory: ' + bin)
    console.log('Run wp-acre connect from a new terminal with that directory on PATH.')
}

async function main() {
    switch (command) {
        case 'setup': case 'update':
            return setup(command === 'update')
        case 'uninstall': {
            const state = installed()
            if (!state) return console.log('wp-acre is not installed')
            uninstall(state)
            if (state.path) configurePath(false)
            for (const [name, hash] of Object.entries(state.skills)) skill(name, hash, true)
            return console.log('Removed wp-acre. Session files preserved in ' + home)
        }
        case 'skill': {
            const state = installed()
            if (!state || args[0] !== 'install' || !args[1]) throw new Error('Use npx wp-acre skill install codex|claude|cursor|agents|all after setup')
            for (const name of agents(args[1])) {
                state.skills[name] = skill(name, state.skills[name])
                save(state)
            }
            return
        }
        case '--version': return console.log(version)
        case 'help': case '--help':
            return console.log('npx wp-acre setup [--skills codex,claude,cursor,agents] [--path] [--non-interactive] [--download]\nnpx wp-acre update | uninstall | skill install all\nnpx wp-acre doctor | connect | status | session open | exec | run | inspect | history | disconnect')
        default: {
            if (!installed()) throw new Error('Run npx wp-acre setup first')
            const child = spawnSync(java(), cliArgs([command, ...args]), { stdio: 'inherit' })
            if (child.error) throw child.error
            process.exitCode = child.status ?? 1
        }
    }
}

main().catch(error => {
    console.error('wp-acre: ' + error.message)
    process.exitCode = 1
})
