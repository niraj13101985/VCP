file_path = r"c:\VCP_3DX_Widget_Code\vue-dashboard\vcp-local-auth-backend\src\main\java\com\vcp\localauth\threedx\ThreeDxService.java"
with open(file_path, 'r', encoding='utf-8') as f:
    content = f.read()

old = "public matrix.db.Context getMatrixContext(String sessionKey, String securityContext) {"
idx = content.find(old)
if idx == -1:
    print("Method not found!")
else:
    # Find the end of the method (matching closing brace)
    brace_count = 0
    end_idx = idx
    found_first = False
    for i in range(idx, len(content)):
        if content[i] == '{':
            brace_count += 1
            found_first = True
        elif content[i] == '}':
            brace_count -= 1
            if found_first and brace_count == 0:
                end_idx = i + 1
                break
    
    old_method = content[idx:end_idx]
    print(f"Found method at {idx}-{end_idx} ({len(old_method)} chars)")
    print(f"First 100: {old_method[:100]}")
    print(f"Last 50: {old_method[-50:]}")
