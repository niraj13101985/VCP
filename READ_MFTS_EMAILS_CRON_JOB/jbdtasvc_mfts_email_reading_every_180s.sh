#!/bin/bash

# Define a human-readable timestamp for log lines
START_DATE_TIME=$(date +'%Y-%m-%d %H:%M:%S')

# Use a filename-safe timestamp for the log filename (no spaces or colons)
FILE_TS=$(date +'%Y%m%d_%H%M%S')
LOG_FILE="/home/jbdtasvc/logsMFTSEmails/jbdtasvcMFTSEmails_${FILE_TS}.log"

# Ensure log directory exists and the file is creatable
mkdir -p "$(dirname "$LOG_FILE")"
touch "$LOG_FILE" || { echo "Cannot create log file \"$LOG_FILE\"" >&2; exit 1; }

# Note: always quote "$LOG_FILE" to avoid ambiguous redirect
echo "jbdtasvc_mfts_email_reading_every_180s.sh execution----------" >> "$LOG_FILE" 2>&1
# --- This script runs once, 60 seconds apart ---

# First execution (use human-readable timestamp inside the log line)
echo "${START_DATE_TIME}: Starts Java Program Execution For MFTS Emails Reading" >> "$LOG_FILE" 2>&1

if [ -h /opt/ds/java/default ] ; then
  export JAVA_DEFAULT=/opt/ds/java/jdk-21.0.8+9/bin/java
else
  echo "/opt/ds/java/default: No such file or directory exists" >> "$LOG_FILE" 2>&1
fi

cd "/home/jbdtasvc" || { echo "${START_DATE_TIME}: cd /home/jbdtasvc failed" >> "$LOG_FILE" 2>&1; exit 1; }

# Define variables for clarity
JAVA_SOURCE="jbdtasvc_MFTS_Imap_EmailProcessor.java"
MAIN_CLASS="jbdtasvc_MFTS_Imap_EmailProcessor"
DEPENDENCY_JARS="dsis_jbdtasvc_integration_webclient.jar:lib/*" # Colon-separated list of JARs

# Compile the Java program
echo "Compiling $JAVA_SOURCE..." >> "$LOG_FILE" 2>&1

# Uncomment and adjust the compile line if you want to compile here:
"${JAVA_DEFAULT%/java}/javac" -cp "$DEPENDENCY_JARS:." "$JAVA_SOURCE" >> "$LOG_FILE" 2>&1

if [ $? -ne 0 ]; then
  echo "Compilation failed." >> "$LOG_FILE" 2>&1
  exit 1
fi

# Run the Java class
echo "Executing $MAIN_CLASS..." >> "$LOG_FILE" 2>&1
# Uncomment and adjust the run line to execute the class:
"${JAVA_DEFAULT}" -cp "$DEPENDENCY_JARS:.:/home/jbdtasvc" "$MAIN_CLASS" "$LOG_FILE" >> "$LOG_FILE" 2>&1

# Ends execution (use current timestamp for end)
echo "$(date +'%Y-%m-%d %H:%M:%S'): Ends Java Program Execution For MFTS Emails Reading" >> "$LOG_FILE" 2>&1

# Check if the file exists
if [ -f "$LOG_FILE" ]; then
    # Count the number of lines and store it in a variable
    LINE_COUNT=$(wc -l < "$LOG_FILE")

    # Print the result
    echo "The log file '$LOG_FILE' has $LINE_COUNT lines."
	
	# Check if the line count is 1
    if [ "$LINE_COUNT" -eq 5 ] || [ "$LINE_COUNT" -eq 8 ]; then
        echo "Log file '$LOG_FILE' contains only one line. Deleting log file..."
        rm "$LOG_FILE"
        echo "Log file deleted."
	fi	
	
else
    echo "Log file '$LOG_FILE' not found."
fi


# Define the target directory
TARGET_DIR="/home/jbdtasvc/logsMFTSEmails"

# Check if the directory exists to avoid errors
if [ -d "$TARGET_DIR" ]; then
    echo "Deleting files older than 5 days in $TARGET_DIR..."
    
    # Find and delete regular files older than 5 days
    find "$TARGET_DIR" -type f -mtime +5 -delete
    
    echo "Cleanup complete."
else
    echo "Error: Directory $TARGET_DIR does not exist."
    exit 1
fi

