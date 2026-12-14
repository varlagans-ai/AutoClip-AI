import bpy
import math
from mathutils import Vector

# A small, self-contained claymation render test.
bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete(use_global=False)

def clay_material(name, color, roughness=0.82):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = (*color, 1.0)
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (*color, 1.0)
    bsdf.inputs["Roughness"].default_value = roughness
    bsdf.inputs["Subsurface Weight"].default_value = 0.045
    return mat

hoodie = clay_material("Matte black clay hoodie", (0.018, 0.022, 0.030))
skin = clay_material("Warm terracotta clay skin", (0.55, 0.27, 0.17))
hair = clay_material("Deep brown sculpted clay hair", (0.045, 0.025, 0.018))
white = clay_material("Warm ivory eyes", (0.88, 0.82, 0.68))
dark = clay_material("Dark pupils", (0.018, 0.012, 0.010))
accent = clay_material("Soft coral mouth", (0.34, 0.075, 0.060))
floor_mat = clay_material("Warm sand backdrop", (0.34, 0.27, 0.20))

def uv_sphere(name, location, scale, material, segments=32, rings=20):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments, ring_count=rings, location=location)
    obj = bpy.context.object
    obj.name = name
    obj.scale = scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    bpy.ops.object.shade_smooth()
    obj.data.materials.append(material)
    return obj

# Oversized hoodie torso and rounded hood.
uv_sphere("Hoodie body", (0, 0, 1.15), (0.68, 0.43, 0.82), hoodie)
uv_sphere("Hood behind head", (0, 0.20, 1.86), (0.61, 0.34, 0.66), hoodie)
uv_sphere("Neck", (0, -0.02, 1.82), (0.23, 0.22, 0.28), skin)

# Head and ears.
uv_sphere("Head", (0, -0.10, 2.30), (0.55, 0.48, 0.66), skin)
uv_sphere("Left ear", (-0.53, -0.09, 2.28), (0.13, 0.13, 0.19), skin)
uv_sphere("Right ear", (0.53, -0.09, 2.28), (0.13, 0.13, 0.19), skin)

# Large friendly eyes facing the camera (-Y).
for x in (-0.20, 0.20):
    uv_sphere("Eye", (x, -0.535, 2.39), (0.105, 0.055, 0.135), white)
    uv_sphere("Pupil", (x + 0.012, -0.584, 2.385), (0.048, 0.026, 0.070), dark)
    uv_sphere("Eye highlight", (x + 0.027, -0.607, 2.42), (0.018, 0.012, 0.022), white)

# Small nose and smile.
uv_sphere("Nose", (0, -0.585, 2.23), (0.075, 0.075, 0.065), skin)
smile = uv_sphere("Smile", (0, -0.548, 2.10), (0.105, 0.025, 0.035), accent)

# Curly hair cap and individual clay curls.
uv_sphere("Hair cap", (0, -0.005, 2.78), (0.58, 0.49, 0.34), hair)
for i in range(11):
    angle = (i / 10.0) * math.pi
    x = -0.49 + i * 0.098
    z = 2.78 + 0.17 * math.sin(angle)
    uv_sphere("Sculpted hair curl", (x, -0.30, z), (0.15, 0.16, 0.16), hair, 24, 16)

# Rounded sleeves and hands.
for side in (-1, 1):
    arm = uv_sphere("Hoodie sleeve", (side * 0.67, -0.01, 1.34), (0.24, 0.29, 0.63), hoodie)
    arm.rotation_euler[1] = side * math.radians(24)
    uv_sphere("Hand", (side * 0.79, -0.06, 0.82), (0.17, 0.16, 0.17), skin)

# Seated legs.
for side in (-1, 1):
    leg = uv_sphere("Hoodie trouser leg", (side * 0.31, -0.03, 0.42), (0.30, 0.38, 0.47), hoodie)
    leg.rotation_euler[1] = side * math.radians(9)
    uv_sphere("Shoe", (side * 0.32, -0.24, 0.12), (0.30, 0.43, 0.15), dark)

# Simple studio floor.
bpy.ops.mesh.primitive_plane_add(size=200, location=(0, 0, -0.04))
floor = bpy.context.object
floor.name = "Matte studio floor"
floor.data.materials.append(floor_mat)

# Camera.
bpy.ops.object.camera_add(location=(4.6, -7.8, 3.55))
camera = bpy.context.object
direction = Vector((0, -0.02, 1.48)) - camera.location
camera.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()
camera.data.type = "ORTHO"
camera.data.ortho_scale = 4.45
bpy.context.scene.camera = camera

# Soft warm studio lighting.
def area_light(name, location, energy, size, color):
    bpy.ops.object.light_add(type="AREA", location=location)
    light = bpy.context.object
    light.name = name
    light.data.energy = energy
    light.data.shape = "DISK"
    light.data.size = size
    light.data.color = color
    target = Vector((0, 0, 1.5)) - light.location
    light.rotation_euler = target.to_track_quat("-Z", "Y").to_euler()

area_light("Large warm key", ( -3.8, -4.5, 6.0), 520, 4.0, (1.0, 0.78, 0.58))
area_light("Soft fill", (4.0, -2.5, 3.6), 260, 3.5, (0.72, 0.82, 1.0))
area_light("Hair rim", (1.0, 3.0, 5.0), 420, 3.0, (1.0, 0.65, 0.40))

scene = bpy.context.scene
scene.render.engine = "BLENDER_EEVEE_NEXT"
scene.eevee.taa_render_samples = 32
scene.render.resolution_x = 768
scene.render.resolution_y = 768
scene.render.resolution_percentage = 100
scene.render.image_settings.file_format = "PNG"
scene.render.filepath = "output/clay_character_test.png"
scene.render.film_transparent = False
scene.world.color = (0.12, 0.12, 0.12)
scene.view_settings.view_transform = "AgX"
scene.camera.data.lens = 50

# Gentle contact shadows and a clean, warm studio look.
scene.render.image_settings.color_mode = "RGBA"
scene.camera.data.dof.use_dof = False

bpy.ops.wm.save_as_mainfile(filepath="output/clay_character_test.blend")
bpy.ops.render.render(write_still=True)
print("BLENDER_CLAY_TEST_RENDERED")
