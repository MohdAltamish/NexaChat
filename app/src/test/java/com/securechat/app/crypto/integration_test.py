import os
import re
import sys
import time
import xml.etree.ElementTree as ET

ADB = "/Users/mohdaltamish/Library/Android/sdk/platform-tools/adb"
PKG = "com.securechat.app.debug"

def run_cmd(cmd):
    import subprocess
    res = subprocess.run(cmd, shell=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    return res.stdout

def dump_and_find(resource_id):
    run_cmd(f"{ADB} shell uiautomator dump /sdcard/window_dump.xml")
    run_cmd(f"{ADB} pull /sdcard/window_dump.xml .temp_dump.xml")
    if not os.path.exists(".temp_dump.xml"):
        return None
    try:
        tree = ET.parse(".temp_dump.xml")
        root = tree.getroot()
        for node in root.iter("node"):
            r_id = node.attrib.get("resource-id", "")
            if resource_id in r_id:
                bounds = node.attrib.get("bounds", "")
                match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
                if match:
                    x1, y1, x2, y2 = map(int, match.groups())
                    return (x1 + x2) // 2, (y1 + y2) // 2
    except Exception as e:
        print(f"Error parsing dump: {e}")
    finally:
        if os.path.exists(".temp_dump.xml"):
            os.remove(".temp_dump.xml")
    return None

def click_element(resource_id, label=""):
    coords = dump_and_find(resource_id)
    if coords:
        print(f"  [Action] Clicking {label or resource_id} at {coords}")
        run_cmd(f"{ADB} shell input tap {coords[0]} {coords[1]}")
        time.sleep(1.5)
        return True
    print(f"  [Warning] Failed to find {label or resource_id}")
    return False

def scroll_down():
    print("  [Action] Scrolling down...")
    run_cmd(f"{ADB} shell input swipe 500 1500 500 500")
    time.sleep(1.5)

def type_text(resource_id, text, label=""):
    if click_element(resource_id, label):
        # Clear field by deleting backspaces
        for _ in range(30):
            run_cmd(f"{ADB} shell input keyevent 67")
        # Type text
        print(f"  [Action] Typing '{text}' into {label or resource_id}")
        run_cmd(f"{ADB} shell input text '{text}'")
        time.sleep(1)
        return True
    return False

def type_text_by_class(class_name, text, label=""):
    run_cmd(f"{ADB} shell uiautomator dump /sdcard/window_dump.xml")
    run_cmd(f"{ADB} pull /sdcard/window_dump.xml .temp_dump.xml")
    if not os.path.exists(".temp_dump.xml"):
        return False
    try:
        tree = ET.parse(".temp_dump.xml")
        root = tree.getroot()
        for node in root.iter("node"):
            cls = node.attrib.get("class", "")
            if class_name in cls:
                bounds = node.attrib.get("bounds", "")
                match = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
                if match:
                    x1, y1, x2, y2 = map(int, match.groups())
                    x, y = (x1 + x2) // 2, (y1 + y2) // 2
                    run_cmd(f"{ADB} shell input tap {x} {y}")
                    time.sleep(0.5)
                    for _ in range(30):
                        run_cmd(f"{ADB} shell input keyevent 67")
                    print(f"  [Action] Typing '{text}' into dialog EditText")
                    run_cmd(f"{ADB} shell input text '{text}'")
                    time.sleep(1)
                    return True
    except Exception as e:
        print(f"Error: {e}")
    finally:
        if os.path.exists(".temp_dump.xml"):
            os.remove(".temp_dump.xml")
    return False

def get_focused_activity():
    output = run_cmd(f"{ADB} shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'")
    match = re.search(r"com\.securechat\.app\.debug/([a-zA-Z0-9\._]+)", output)
    return match.group(1) if match else "Unknown"

def wait_for_activity(activity_name, timeout=10):
    print(f"Waiting for {activity_name}...")
    start = time.time()
    while time.time() - start < timeout:
        current = get_focused_activity()
        if activity_name in current:
            print(f"  [Success] Arrived at {current}")
            time.sleep(1.5)
            return True
        time.sleep(1)
    print(f"  [Error] Timeout waiting for {activity_name}. Currently at {get_focused_activity()}")
    return False

def reset_and_launch():
    print("Clearing application data to start fresh...")
    run_cmd(f"{ADB} shell pm clear {PKG}")
    time.sleep(1)
    print("Launching SplashActivity...")
    run_cmd(f"{ADB} shell am start -n {PKG}/com.securechat.app.ui.splash.SplashActivity")
    time.sleep(2)

def logout_current_user():
    print("Logging out current user via UI...")
    click_element("profileButton", "Profile Button")
    if wait_for_activity("ProfileActivity", timeout=5):
        # Scroll down twice to ensure logout button is visible
        scroll_down()
        scroll_down()
        click_element("logoutButton", "Logout Button")
        return wait_for_activity("LoginActivity", timeout=5)
    return False

def register_user(username, email, password, needs_reset=True):
    print(f"\n=== REGISTERING USER: {username} ===")
    if needs_reset:
        reset_and_launch()
    else:
        # Launch app directly
        run_cmd(f"{ADB} shell am start -n {PKG}/com.securechat.app.ui.splash.SplashActivity")
        time.sleep(2)
        
    if not wait_for_activity("LoginActivity"):
        return False
    
    # Click "Create account"
    if not click_element("createAccountButton", "Create Account Button"):
        return False
    if not wait_for_activity("RegisterActivity"):
        return False

    # Type fields
    type_text("usernameInput", username, "Username Input")
    type_text("emailInput", email, "Email Input")
    type_text("passwordInput", password, "Password Input")
    type_text("confirmPasswordInput", password, "Confirm Password Input")
    
    # Agree to terms
    click_element("termsCheckbox", "Terms Checkbox")
    
    # Click register
    click_element("registerButton", "Register Button")
    
    # Wait for home activity
    return wait_for_activity("HomeActivity", timeout=15)

def login_user(username, password):
    print(f"\n=== LOGGING IN USER: {username} ===")
    if not logout_current_user():
        print("Failed to logout via UI. Resetting app and launching...")
        reset_and_launch()
        if not wait_for_activity("LoginActivity"):
            return False
    
    type_text("usernameInput", username, "Username Input")
    type_text("passwordInput", password, "Password Input")
    click_element("loginButton", "Login Button")
    
    return wait_for_activity("HomeActivity", timeout=15)

def main():
    alice_username = "alice_test"
    bob_username = "bob_test"
    alice_email = "alice_test@test.com"
    bob_email = "bob_test@test.com"

    # Clean local MongoDB database
    print("Clearing test users from local MongoDB database...")
    mongosh_cmd = "/opt/homebrew/bin/mongosh \"mongodb://localhost:27017/securechat_db\" --eval \"db.users.find({username: {\\$in: ['alice_test', 'bob_test']}}).forEach(function(u) { db.public_keys.deleteMany({userId: u._id.toString()}); }); db.users.deleteMany({username: {\\$in: ['alice_test', 'bob_test']}}); db.messages.deleteMany({}); db.conversations.deleteMany({}); db.sessions.deleteMany({});\""
    run_cmd(mongosh_cmd)

    # 1. Register Alice (needs reset to start fresh)
    if not register_user(alice_username, alice_email, "P@ssword123", needs_reset=True):
        print("[FAIL] Failed to register Alice")
        sys.exit(1)
    print(f"[OK] Alice ({alice_username}) registered successfully!")

    # 2. Log out Alice and Register Bob (do NOT reset, just log out and use existing keys)
    print(f"\n=== LOGGING OUT ALICE AND REGISTERING BOB ===")
    if not logout_current_user():
        print("[FAIL] Failed to log out Alice")
        sys.exit(1)
        
    if not register_user(bob_username, bob_email, "P@ssword123", needs_reset=False):
        print("[FAIL] Failed to register Bob")
        sys.exit(1)
    print(f"[OK] Bob ({bob_username}) registered successfully!")

    # 3. From Bob's screen, start conversation with Alice
    print(f"\n=== BOB ({bob_username}) INITIATING CHAT WITH ALICE ({alice_username}) ===")
    click_element("fabNewChat", "New Chat FAB")
    time.sleep(1.5)
    
    # Type Alice in the programmatic dialog EditText
    type_text_by_class("android.widget.EditText", alice_username, "Dialog Username Field")
    click_element("android:id/button1", "Start Button")
    
    # Wait for ChatActivity
    if not wait_for_activity("ChatActivity", timeout=12):
        print("[FAIL] Chat screen didn't open with Alice")
        sys.exit(1)
        
    # Send message from Bob to Alice
    print("\n=== BOB SENDING SECURE MESSAGE TO ALICE ===")
    type_text("messageInput", "Hello Alice! This is a secure E2E message.", "Message Input")
    click_element("sendButton", "Send Button")
    time.sleep(2)
    
    # Go back to HomeActivity
    print("Returning to HomeActivity...")
    run_cmd(f"{ADB} shell input keyevent 4")
    time.sleep(2)

    # 4. Log out Bob and Log in Alice to receive the message
    if not login_user(alice_username, "P@ssword123"):
        print("[FAIL] Failed to log back in as Alice")
        sys.exit(1)
        
    # Wait for database sync & UI rebuild
    time.sleep(3)
    
    # Click Bob's conversation row on Alice's HomeActivity conversation list
    print("\n=== ALICE OPENING BOB'S CONVERSATION ===")
    click_element("conversationRecyclerView", "Conversation List Row")
    
    if not wait_for_activity("ChatActivity", timeout=10):
        print("[FAIL] Alice failed to open chat window")
        sys.exit(1)
        
    # Wait for decryption and display
    time.sleep(3)
    
    # Read the text views to confirm message exists
    print("\n=== VERIFYING MESSAGE RECEIVED AND DECRYPTED ===")
    run_cmd(f"{ADB} shell uiautomator dump /sdcard/window_dump.xml")
    run_cmd(f"{ADB} pull /sdcard/window_dump.xml .temp_dump.xml")
    
    decrypted_success = False
    if os.path.exists(".temp_dump.xml"):
        with open(".temp_dump.xml", "r") as f:
            content = f.read()
            if "Hello Alice! This is a secure E2E message." in content:
                decrypted_success = True
        os.remove(".temp_dump.xml")
        
    if decrypted_success:
        print("\n🎉 [SUCCESS] The secure message was successfully sent, routed, cached offline, received, and decrypted!")
    else:
        print("\n❌ [FAIL] Secure message was not found in the chat bubble UI.")

if __name__ == "__main__":
    main()
