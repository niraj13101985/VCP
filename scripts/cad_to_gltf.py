#!/usr/bin/env python3
"""
CAD to glTF converter using OCP (OpenCascade Python).
Supports: STEP, STP, IGES, IGS, BREP
Outputs: glTF binary (.glb) for browser rendering with Three.js.

Usage:
    python cad_to_gltf.py <input_file> <output_file.glb>
"""

import sys
import os
import json
import struct
import tempfile

def read_step(filepath):
    """Read a STEP file and return a TopoDS_Shape."""
    from OCP.STEPControl import STEPControl_Reader
    from OCP.IFSelect import IFSelect_RetDone

    reader = STEPControl_Reader()
    status = reader.ReadFile(filepath)
    if status != IFSelect_RetDone:
        raise RuntimeError(f"Failed to read STEP file: status={status}")
    reader.TransferRoots()
    return reader.OneShape()


def read_iges(filepath):
    """Read an IGES file and return a TopoDS_Shape."""
    from OCP.IGESControl import IGESControl_Reader
    from OCP.IFSelect import IFSelect_RetDone

    reader = IGESControl_Reader()
    status = reader.ReadFile(filepath)
    if status != IFSelect_RetDone:
        raise RuntimeError(f"Failed to read IGES file: status={status}")
    reader.TransferRoots()
    return reader.OneShape()


def read_brep(filepath):
    """Read a BREP file and return a TopoDS_Shape."""
    from OCP.BRep import BRep_Builder
    from OCP.TopoDS import TopoDS_Shape
    from OCP.BRepTools import BRepTools

    shape = TopoDS_Shape()
    builder = BRep_Builder()
    success = BRepTools.Read_s(shape, filepath, builder)
    if not success:
        raise RuntimeError("Failed to read BREP file")
    return shape


# Quality presets: linear deflection as a fraction of the model diagonal, angular deflection in radians.
QUALITY = {
    'fast':     (0.004, 0.8),
    'balanced': (0.0015, 0.5),
    'fine':     (0.0005, 0.3),
}


def tessellate_shape(shape, quality='balanced'):
    """Tessellate a shape and return vertices, normals, and triangle indices."""
    from OCP.BRepMesh import BRepMesh_IncrementalMesh
    from OCP.Bnd import Bnd_Box
    from OCP.BRepBndLib import BRepBndLib
    import math

    bbox = Bnd_Box()
    BRepBndLib.Add_s(shape, bbox)
    xmin, ymin, zmin, xmax, ymax, zmax = bbox.Get()
    diag = math.sqrt((xmax-xmin)**2 + (ymax-ymin)**2 + (zmax-zmin)**2)

    rel, angular = QUALITY.get(quality, QUALITY['balanced'])
    linear_deflection = max(diag * rel, 1e-6)
    print(f"Quality={quality} diag={diag:.1f} linear={linear_deflection:.4f} angular={angular} rad", file=sys.stderr)

    # isRelative=False, angle in radians, parallel=True (uses all CPU cores)
    BRepMesh_IncrementalMesh(shape, linear_deflection, False, angular, True)
    from OCP.TopExp import TopExp_Explorer
    from OCP.TopAbs import TopAbs_FACE
    from OCP.BRep import BRep_Tool
    from OCP.TopLoc import TopLoc_Location
    from OCP.TopoDS import TopoDS
    from OCP.gp import gp_Pnt, gp_Vec

    vertices = []
    normals = []
    indices = []
    vertex_offset = 0

    explorer = TopExp_Explorer(shape, TopAbs_FACE)
    while explorer.More():
        face_shape = explorer.Current()
        face = TopoDS.Face_s(face_shape)  # Downcast Shape → Face
        location = TopLoc_Location()

        triangulation = BRep_Tool.Triangulation_s(face, location)
        if triangulation is None:
            explorer.Next()
            continue

        transform = location.Transformation()
        nb_nodes = triangulation.NbNodes()
        nb_triangles = triangulation.NbTriangles()

        # Get vertices
        for i in range(1, nb_nodes + 1):
            node = triangulation.Node(i)
            p = node.Transformed(transform)
            vertices.extend([p.X(), p.Y(), p.Z()])

        # Get normals (if available)
        has_normals = triangulation.HasNormals()
        if has_normals:
            for i in range(1, nb_nodes + 1):
                n = triangulation.Normal(i)
                normals.extend([n.X(), n.Y(), n.Z()])
        else:
            # Generate flat normals (placeholder)
            for i in range(nb_nodes):
                normals.extend([0, 1, 0])

        # Get triangle indices
        from OCP.TopAbs import TopAbs_REVERSED
        reversed_face = face_shape.Orientation() == TopAbs_REVERSED

        for i in range(1, nb_triangles + 1):
            tri = triangulation.Triangle(i)
            n1, n2, n3 = tri.Get()
            if reversed_face:
                n1, n2, n3 = n1, n3, n2
            indices.extend([
                n1 - 1 + vertex_offset,
                n2 - 1 + vertex_offset,
                n3 - 1 + vertex_offset
            ])

        vertex_offset += nb_nodes
        explorer.Next()

    return vertices, normals, indices


def build_glb(vertices, normals, indices):
    """Build a minimal glTF binary (.glb) from mesh data."""
    import struct

    # Build buffer data
    from array import array
    vert_bytes = array('f', vertices).tobytes()
    norm_bytes = array('f', normals).tobytes()
    idx_bytes = array('I', indices).tobytes()

    # Pad each to 4-byte boundary
    def pad4(b):
        r = len(b) % 4
        return b + b'\x00' * (4 - r) if r else b

    vert_bytes = pad4(vert_bytes)
    norm_bytes = pad4(norm_bytes)
    idx_bytes = pad4(idx_bytes)

    buffer_data = vert_bytes + norm_bytes + idx_bytes
    total_buffer_len = len(buffer_data)

    nb_vertices = len(vertices) // 3
    nb_indices = len(indices)

    # Compute bounding box
    xs, ys, zs = vertices[0::3], vertices[1::3], vertices[2::3]
    min_x, max_x = min(xs), max(xs)
    min_y, max_y = min(ys), max(ys)
    min_z, max_z = min(zs), max(zs)

    gltf = {
        "asset": {"version": "2.0", "generator": "VCP CAD Converter (OCP)"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"mesh": 0, "name": "CADModel"}],
        "meshes": [{
            "primitives": [{
                "attributes": {"POSITION": 0, "NORMAL": 1},
                "indices": 2,
                "material": 0
            }]
        }],
        "materials": [{
            "pbrMetallicRoughness": {
                "baseColorFactor": [0.69, 0.745, 0.773, 1.0],
                "metallicFactor": 0.15,
                "roughnessFactor": 0.55
            },
            "doubleSided": True
        }],
        "accessors": [
            {  # 0: POSITION
                "bufferView": 0, "componentType": 5126, "count": nb_vertices,
                "type": "VEC3",
                "min": [min_x, min_y, min_z],
                "max": [max_x, max_y, max_z]
            },
            {  # 1: NORMAL
                "bufferView": 1, "componentType": 5126, "count": nb_vertices,
                "type": "VEC3"
            },
            {  # 2: INDICES
                "bufferView": 2, "componentType": 5125, "count": nb_indices,
                "type": "SCALAR"
            }
        ],
        "bufferViews": [
            {"buffer": 0, "byteOffset": 0, "byteLength": len(vert_bytes), "target": 34962},
            {"buffer": 0, "byteOffset": len(vert_bytes), "byteLength": len(norm_bytes), "target": 34962},
            {"buffer": 0, "byteOffset": len(vert_bytes) + len(norm_bytes), "byteLength": len(idx_bytes), "target": 34963}
        ],
        "buffers": [{"byteLength": total_buffer_len}]
    }

    json_str = json.dumps(gltf, separators=(',', ':'))
    json_bytes = json_str.encode('utf-8')
    # Pad JSON to 4-byte boundary
    json_pad = (4 - len(json_bytes) % 4) % 4
    json_bytes += b' ' * json_pad

    # GLB header: magic, version, length
    # JSON chunk: length, type, data
    # BIN chunk: length, type, data
    json_chunk = struct.pack('<II', len(json_bytes), 0x4E4F534A) + json_bytes
    bin_chunk = struct.pack('<II', total_buffer_len, 0x004E4942) + buffer_data

    total_length = 12 + len(json_chunk) + len(bin_chunk)
    header = struct.pack('<III', 0x46546C67, 2, total_length)

    return header + json_chunk + bin_chunk


def convert(input_path, output_path, quality='balanced'):
    """Main conversion: CAD file → glTF binary."""
    ext = os.path.splitext(input_path)[1].lower()

    print(f"Reading {ext} file: {input_path}", file=sys.stderr)

    if ext in ('.step', '.stp'):
        shape = read_step(input_path)
    elif ext in ('.iges', '.igs'):
        shape = read_iges(input_path)
    elif ext in ('.brep', '.brp'):
        shape = read_brep(input_path)
    else:
        raise ValueError(f"Unsupported format: {ext}")

    print("Tessellating...", file=sys.stderr)
    import time
    t0 = time.time()
    vertices, normals, indices = tessellate_shape(shape, quality)
    print(f'Tessellation took {time.time() - t0:.1f}s', file=sys.stderr)
    print(f"Mesh: {len(vertices)//3} vertices, {len(indices)//3} triangles", file=sys.stderr)

    if not vertices or not indices:
        raise RuntimeError("Tessellation produced no geometry")

    print("Building glTF binary...", file=sys.stderr)
    glb_data = build_glb(vertices, normals, indices)

    with open(output_path, 'wb') as f:
        f.write(glb_data)

    print(f"Output: {output_path} ({len(glb_data)} bytes)", file=sys.stderr)
    # Print result as JSON to stdout for the Java backend to parse
    print(json.dumps({
        "success": True,
        "vertices": len(vertices) // 3,
        "triangles": len(indices) // 3,
        "fileSize": len(glb_data)
    }))


if __name__ == '__main__':
    if len(sys.argv) not in (3, 4):
        print(f"Usage: {sys.argv[0]} <input.step> <output.glb> [fast|balanced|fine]", file=sys.stderr)
        sys.exit(1)

    try:
        convert(sys.argv[1], sys.argv[2], sys.argv[3] if len(sys.argv) == 4 else 'balanced')
    except Exception as e:
        print(json.dumps({"success": False, "error": str(e)}))
        sys.exit(1)
