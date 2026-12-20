// Converts the animations of a Blockbench Modded Entity model into NeoForge's JSON entity animations.
//
// Usage: node scripts/convert_bbmodel_animations.js <model.bbmodel> <output directory>
//
// Writes one <animation name>.json per animation into the output directory, after deleting the .json files already
// there, so the directory always mirrors the model. A model at
// assets/<namespace>/neoforge/animations/entity/<folder>/<name>.json loads as <namespace>:<folder>/<name>.
//
// The keyframe values are the ones Blockbench's own Java export writes, because NeoForge passes them through the same
// posVec, degreeVec, and scaleVec conversions as that export's code. Bezier keyframes and Molang expressions have no
// equivalent there, so the script refuses them instead of exporting them wrong.
const fs = require('fs');
const path = require('path');

const CHANNELS = ['rotation', 'position', 'scale'];
// Blockbench's Java export holds a step or a pre/post jump this long before the next value takes over
const HOLD_SECONDS = 0.001;

function fail(message) {
    console.error(`convert_bbmodel_animations: ${message}`);
    process.exit(1);
}

function roundForJson(value) {
    return Math.round(value * 1e6) / 1e6;
}

function numericComponent(dataPoint, axis, where) {
    const value = Number(dataPoint[axis]);
    if (dataPoint[axis] === '' || !Number.isFinite(value)) {
        fail(`${where}: ${axis} is "${dataPoint[axis]}", but only plain numbers convert`);
    }
    return value;
}

// Blockbench's frame and entity-model space differ by a half turn about z, which the Java export applies per channel
function toModelFrame(channel, x, y, z) {
    if (channel === 'position') {
        return [-x, y, z];
    }
    if (channel === 'rotation') {
        return [-x, -y, z];
    }
    return [x, y, z];
}

function convertChannel(channel, keyframes, where) {
    const sorted = keyframes.slice().sort((a, b) => a.time - b.time);
    const converted = [];
    const push = (time, dataPoint, interpolation, label) => {
        const values = toModelFrame(channel,
            numericComponent(dataPoint, 'x', label),
            numericComponent(dataPoint, 'y', label),
            numericComponent(dataPoint, 'z', label));
        converted.push({
            timestamp: roundForJson(time),
            target: values.map(roundForJson),
            interpolation: `minecraft:${interpolation}`,
        });
    };
    sorted.forEach((keyframe, index) => {
        const label = `${where} ${channel} keyframe at ${keyframe.time}s`;
        const interpolation = keyframe.interpolation || 'linear';
        if (interpolation === 'bezier') {
            fail(`${label}: bezier keyframes have no NeoForge equivalent`);
        }
        const exported = interpolation === 'catmullrom' ? 'catmullrom' : 'linear';
        push(keyframe.time, keyframe.data_points[0], exported, label);
        if (keyframe.data_points[1]) {
            push(keyframe.time + HOLD_SECONDS, keyframe.data_points[1], exported, label);
        } else if (interpolation === 'step' && sorted[index + 1]) {
            push(sorted[index + 1].time - HOLD_SECONDS, keyframe.data_points[0], 'linear', label);
        }
    });
    return converted;
}

function convertAnimation(animation) {
    const channels = [];
    for (const animator of Object.values(animation.animators || {})) {
        if (animator.type && animator.type !== 'bone') {
            continue;
        }
        for (const channel of CHANNELS) {
            const keyframes = (animator.keyframes || []).filter(keyframe => keyframe.channel === channel);
            if (keyframes.length === 0) {
                continue;
            }
            channels.push({
                bone: animator.name,
                target: `minecraft:${channel}`,
                keyframes: convertChannel(channel, keyframes, `${animation.name}, bone ${animator.name}`),
            });
        }
    }
    return {
        length: roundForJson(Number(animation.length)),
        loop: animation.loop === 'loop',
        animations: channels,
    };
}

const [modelPath, outputDirectory] = process.argv.slice(2);
if (!modelPath || !outputDirectory) {
    fail('usage: node scripts/convert_bbmodel_animations.js <model.bbmodel> <output directory>');
}
const model = JSON.parse(fs.readFileSync(modelPath, 'utf8'));
const animations = model.animations || [];
if (animations.length === 0) {
    fail(`${modelPath} has no animations`);
}
const names = animations.map(animation => animation.name);
const duplicate = names.find((name, index) => names.indexOf(name) !== index);
if (duplicate) {
    fail(`two animations are named "${duplicate}"`);
}
const invalid = names.find(name => !/^[a-z0-9_.-]+$/.test(name));
if (invalid) {
    fail(`"${invalid}" is not a valid resource path; use lowercase letters, digits, and _ . -`);
}

const converted = animations.map(animation => [animation.name, convertAnimation(animation)]);
fs.mkdirSync(outputDirectory, {recursive: true});
for (const file of fs.readdirSync(outputDirectory)) {
    if (file.endsWith('.json')) {
        fs.unlinkSync(path.join(outputDirectory, file));
    }
}
for (const [name, json] of converted) {
    // Each keyframe's vector stays on one line, so a file reads as one keyframe per few lines
    const text = JSON.stringify(json, null, 2)
        .replace(/\[\s+(-?[\d.e+-]+),\s+(-?[\d.e+-]+),\s+(-?[\d.e+-]+)\s+\]/g, '[$1, $2, $3]');
    fs.writeFileSync(path.join(outputDirectory, `${name}.json`), text + '\n');
}
console.log(`Wrote ${converted.length} animations to ${outputDirectory}: ${names.join(', ')}`);
