/* electron-builder afterPack hook.
 *
 * electron-builder is configured with an afterPack path, so this file must
 * exist in a fresh checkout or packaging fails before it starts. Packing,
 * icons and (for Windows) executable metadata are all handled by
 * electron-builder itself from package.json; there is nothing platform-
 * specific left to do after the pack step. */
module.exports = async function afterPack() {};
