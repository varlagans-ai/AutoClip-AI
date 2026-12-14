# Blender Clay Render Test

This folder contains a standalone Blender scene generator used to verify that
GitHub Actions can run Blender headlessly without a local PC.

## What it does

- Builds a simple stylized clay character.
- Renders a 768 x 768 PNG.
- Saves the editable Blender project.
- Uploads both files as the `blender-clay-test` workflow artifact.

The workflow runs when files in `blender_test/` change, or can be started
manually from the GitHub Actions page.

No Blender installation is needed on the Android phone. GitHub's hosted runner
installs and runs Blender.
