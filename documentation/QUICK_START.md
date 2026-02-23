# Quick Start Guide - TS/NITF Metadata Extraction

## 5-Minute Setup

### Prerequisites Check
```bash
# Verify ExifTool works
perl C:\Image-ExifTool-13.51\exiftool -ver
# Expected output: 13.51

# Verify NiFi is running
curl -k https://localhost:8443/nifi
# Expected: NiFi login page
```

### Manual NiFi Setup (Recommended)

1. **Open NiFi**
   - URL: https://localhost:8443/nifi
   - Credentials: Auto-generated (check `nifi-app.log` on first start)

2. **Create TS Processor**
   - Drag `ExecuteScript` onto canvas
   - Double-click to configure:
     - Name: `Extract TS Metadata`
     - Script Engine: `Groovy`
     - Script File: `C:\Users\mathe\Desktop\HeleusDev\mft-scripts\groovy\ExtractTSMetadata_fixed.groovy`
   - Settings tab → Auto-terminate `failure` relationship
   - Apply

3. **Create NITF Processor**
   - Drag `ExecuteScript` onto canvas
   - Double-click to configure:
     - Name: `Extract NITF Metadata`
     - Script Engine: `Groovy`
     - Script File: `C:\Users\mathe\Desktop\HeleusDev\mft-scripts\groovy\ExtractNITFMetadata_fixed.groovy`
   - Settings tab → Auto-terminate `failure` relationship
   - Apply

4. **Create Test Flow**

   **For TS files:**
   ```
   GetFile → Extract TS Metadata → LogAttribute
   ```

   **GetFile Configuration:**
   - Input Directory: `C:\Users\mathe\Desktop\HeleusDev\mft\samples\20250907-MQ2025365116-TACEX\2025_0907_114644-Z+1000\images`
   - File Filter: `.*\.ts$`
   - Keep Source File: `true`
   - Polling Interval: `10 sec`

   **LogAttribute Configuration:**
   - Log Level: `info`
   - Attributes to Log: `.*`
   - Settings tab → Auto-terminate `success` relationship

   **For NITF files:**
   ```
   GetFile → Extract NITF Metadata → LogAttribute
   ```

   (Same configuration as above, but File Filter: `.*\.nitf$`)

5. **Connect Processors**
   - Hover over GetFile, drag connection arrow to ExecuteScript
   - Select `success` relationship, click Add
   - Hover over ExecuteScript, drag to LogAttribute
   - Select `success` relationship, click Add

6. **Start and Test**
   - Right-click each processor → Start
   - Wait 10-15 seconds
   - Check logs:
     ```bash
     tail -f C:\nifi-2.6.0\logs\nifi-app.log | grep "LogAttribute"
     ```
   - Look for extracted metadata in the log output

## Automated Setup (Alternative)

If you prefer automation:

```bash
cd C:\Users\mathe\Desktop\HeleusDev\mft-scripts

# Create processors
python setup_nifi_processors.py

# Create test flow
python create_test_flow.py

# Start processors
python start_processors.py

# Check results
tail -f C:\nifi-2.6.0\logs\nifi-app.log | grep "LogAttribute"
```

## Verification

### Check Extracted Metadata

**For TS files**, you should see attributes like:
```
MISB.GPSLatitudeMin: 43.079140
MISB.GPSLatitudeMax: 43.081252
MISB.GPSLongitudeMin: -79.078220
MISB.GPSLongitudeMax: -79.075108
MISB.GPSDateTimeFirst: 2025:09:07 02:48:34.660801Z
MISB.GPSDateTimeLast: 2025:09:07 02:52:09.702801Z
MISB.FrameCount: 5390
System.FileName: niagra_falls_final_with_klv.ts
System.FileSize: 66 MB
```

**For NITF files**, you should see attributes like:
```
NITF.FileSecurityClassification: Unclassified
System.FileName: canberra.nitf
System.FileSize: 8.2 MB
File.FileType: NITF
```

### Troubleshooting

**No files processing?**
- Check GetFile Input Directory exists
- Verify File Filter matches your files
- Check processor is in RUNNING state (green circle)

**No metadata in LogAttribute?**
- Check nifi-app.log for errors
- Verify ExifTool batch file exists
- Test ExifTool manually on a sample file

**Script validation errors?**
- Ensure Script File path is absolute and correct
- Verify Script Body is empty
- Check Groovy syntax in script files

## Next Steps

- Read [README.md](README.md) for complete documentation
- Read [IMPLEMENTATION_SUMMARY.md](IMPLEMENTATION_SUMMARY.md) for technical details
- Modify scripts for your specific metadata needs
- Integrate into your production NiFi flows
- Export as NiFi template for reuse

## Support Files

All files located in: `C:\Users\mathe\Desktop\HeleusDev\mft-scripts\`

**Core Scripts:**
- `groovy/ExtractTSMetadata_fixed.groovy` - Production TS extraction
- `groovy/ExtractNITFMetadata_fixed.groovy` - Production NITF extraction

**Documentation:**
- `README.md` - Complete reference documentation
- `IMPLEMENTATION_SUMMARY.md` - Technical implementation details
- `QUICK_START.md` - This file

**Test Data:**
- Real test files in: `C:\Users\mathe\Desktop\HeleusDev\mft\samples\`

## Quick Test Command

Test ExifTool directly without NiFi:

```bash
# TS file
perl C:\Image-ExifTool-13.51\exiftool -ee -X "C:\Users\mathe\Desktop\HeleusDev\mft\samples\20250907-MQ2025365116-TACEX\2025_0907_114644-Z+1000\images\niagra_falls_final_with_klv.ts" | head -100

# NITF file
perl C:\Image-ExifTool-13.51\exiftool -U -b -X "C:\Users\mathe\Desktop\HeleusDev\mft\samples\20250907-MQ2025365116-TACEX\2025_0907_114644-Z+1000\images\canberra.nitf" | head -100
```

Expected: XML output with MISB or NITF metadata tags.
