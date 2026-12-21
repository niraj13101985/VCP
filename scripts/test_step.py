"""Generate a small test STEP file and convert to glTF to verify the pipeline."""
import sys
import os

# Generate a simple STEP file using CadQuery
try:
    import cadquery as cq
    
    # Create a simple box with a hole
    result = cq.Workplane("XY").box(10, 8, 5).faces(">Z").hole(3)
    
    test_step = os.path.join(os.path.dirname(__file__), "test_part.step")
    test_glb = os.path.join(os.path.dirname(__file__), "test_part.glb")
    
    # Export as STEP
    cq.exporters.export(result, test_step)
    print(f"Generated test STEP: {test_step} ({os.path.getsize(test_step)} bytes)")
    
    # Now convert using our converter
    from cad_to_gltf import convert
    convert(test_step, test_glb)
    
    print(f"SUCCESS! glTF output: {test_glb} ({os.path.getsize(test_glb)} bytes)")
    
    # Cleanup
    os.remove(test_step)
    os.remove(test_glb)
    
except Exception as e:
    print(f"ERROR: {e}", file=sys.stderr)
    import traceback
    traceback.print_exc()
    sys.exit(1)
