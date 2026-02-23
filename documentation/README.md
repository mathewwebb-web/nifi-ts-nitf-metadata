# TS/NITF Metadata Extraction for Apache NiFi

Groovy ExecuteScript processors for extracting metadata from Transport Stream (.ts) and NITF (National Imagery Transmission Format) files using ExifTool.

## Overview

These scripts extract metadata from motion imagery files and add it as flowfile attributes in Apache NiFi:
- **TS files**: Extracts MISB (Motion Imagery Standards Board) GPS coordinates, timestamps, and system metadata
- **NITF files**: Extracts NITF headers, image segments, security classifications, and GPS data

## Requirements

### Software
- **Apache NiFi** 1.27.x or 2.x
- **ExifTool** (Phil Harvey's Image-ExifTool)
- **Perl** (required by ExifTool)
- **Groovy** (included with NiFi ExecuteScript processor)

### ExifTool Installation

1. Download ExifTool from: https://exiftool.org/
2. Extract to a permanent location (e.g., `C:\Image-ExifTool-13.51\`)
3. Create a batch wrapper at `C:\Users\[username]\bin\exiftool.bat`:

```batch
@echo off
perl "C:\Image-ExifTool-13.51\exiftool" %*
```

4. Verify installation:
```bash
perl C:\Image-ExifTool-13.51\exiftool -ver
```

## Installation

### 1. Script Files

Copy the Groovy scripts to a location accessible by NiFi:
- `ExtractTSMetadata_fixed.groovy` - For Transport Stream files
- `ExtractNITFMetadata_fixed.groovy` - For NITF files

Recommended location: `C:\nifi-scripts\groovy\`

### 2. Create NiFi Processors

#### For TS Files:
1. Drag `ExecuteScript` processor onto the canvas
2. Configure properties:
   - **Script Engine**: `Groovy`
   - **Script File**: `C:\nifi-scripts\groovy\ExtractTSMetadata_fixed.groovy`
   - Leave **Script Body** empty
3. Auto-terminate the `failure` relationship

#### For NITF Files:
1. Drag `ExecuteScript` processor onto the canvas
2. Configure properties:
   - **Script Engine**: `Groovy`
   - **Script File**: `C:\nifi-scripts\groovy\ExtractNITFMetadata_fixed.groovy`
   - Leave **Script Body** empty
3. Auto-terminate the `failure` relationship

### 3. Create Test Flow

Example flow structure:

```
TS Pipeline:
  GetFile (*.ts) → ExtractTSMetadata → LogAttribute → [downstream processors]

NITF Pipeline:
  GetFile (*.nitf) → ExtractNITFMetadata → LogAttribute → [downstream processors]
```

## Extracted Metadata

### TS Files (MISB Metadata)

The TS extraction script extracts metadata from **EVERY MISB frame** in the video:

**Flowfile Attributes** (for quick filtering/routing):

| Attribute | Description | Example |
|-----------|-------------|---------|
| `MISB.GPSLatitudeMin` | Minimum GPS latitude across all frames | `43.079140` |
| `MISB.GPSLatitudeMax` | Maximum GPS latitude across all frames | `43.081252` |
| `MISB.GPSLongitudeMin` | Minimum GPS longitude across all frames | `-79.078220` |
| `MISB.GPSLongitudeMax` | Maximum GPS longitude across all frames | `-79.075108` |
| `MISB.GPSDateTimeFirst` | Timestamp of first MISB frame | `2025:09:07 02:48:34.660801Z` |
| `MISB.GPSDateTimeLast` | Timestamp of last MISB frame | `2025:09:07 02:52:09.702801Z` |
| `MISB.FrameCount` | Total number of MISB frames | `5390` |
| `System.FileName` | Original filename | `niagra_falls_final_with_klv.ts` |
| `System.FileSize` | File size | `66 MB` |
| `File.FileType` | Detected file type | `M2T` |
| `M2TS.Duration` | Video duration | `0:03:35` |
| `H264.ImageWidth` | Video width | `1280` |
| `H264.ImageHeight` | Video height | `720` |
| `mime.type` | Content MIME type | `application/json` |
| `metadata.format` | Metadata format | `misb_json` |

**Flowfile Content** (ALL frame data as JSON):

The flowfile content is replaced with a JSON structure containing ALL MISB frames:

```json
{
  "file_info": {
    "filename": "niagra_falls_final_with_klv.ts",
    "filesize": "66 MB",
    "file_type": "M2T",
    "duration": "0:03:35",
    "width": "1280",
    "height": "720"
  },
  "summary": {
    "total_frames": 5390,
    "gps_latitude_min": 43.079140,
    "gps_latitude_max": 43.081252,
    "gps_longitude_min": -79.078220,
    "gps_longitude_max": -79.075108,
    "gps_datetime_first": "2025:09:07 02:48:34.660801Z",
    "gps_datetime_last": "2025:09:07 02:52:09.702801Z"
  },
  "frames": [
    {
      "frame_index": 0,
      "GPSDateTime": "2025:09:07 02:48:34.660801Z",
      "GPSLatitude": "43.079140",
      "GPSLongitude": "-79.078220",
      "GPSAltitude": "4.89 m",
      "MissionID": "Mission_Niagra",
      "TailNumber": "N97826",
      "PitchAngle": "3.39060640278329",
      "RollAngle": "-6.4912869655446",
      "GPSTrack": "157.601281757839",
      "FrameCenterLatitude": "41.106802",
      "FrameCenterLongitude": "-104.851006",
      "SlantRange": "2291.89056025164",
      "HorizontalFieldOfView": "3.06523231860838",
      "VerticalFieldOfView": "1.72213321126116"
      // ... 30+ more MISB tags per frame ...
    },
    {
      "frame_index": 1,
      // ... all MISB tags for frame 1 ...
    },
    // ... 5388 more frames ...
    {
      "frame_index": 5389,
      // ... all MISB tags for last frame ...
    }
  ]
}
```

This dual approach provides:
- **Attributes**: Fast filtering (route by GPS bounds, frame count, timestamps)
- **JSON Content**: Complete frame-by-frame data for downstream analysis

### NITF Files

The NITF extraction script extracts all available metadata:

| Attribute | Description | Example |
|-----------|-------------|---------|
| `NITF.FileSecurityClassification` | Security classification | `Unclassified` |
| `NITF.OriginatorName` | File originator | `MQ-4C Triton` |
| `NITF.OriginatorStationID` | Station ID | `STATION001` |
| `nitf.classification` | Convenience attribute for classification | `Unclassified` |
| `nitf.originator` | Convenience attribute for originator | `MQ-4C Triton` |
| `nitf.station_id` | Convenience attribute for station ID | `STATION001` |
| `nitf.gps_latitude` | GPS latitude (if available) | `41.106802` |
| `nitf.gps_longitude` | GPS longitude (if available) | `-104.851006` |
| `System.FileName` | Original filename | `canberra.nitf` |
| `System.FileSize` | File size | `8.2 MB` |

## Usage Examples

### Basic Flow

1. Configure `GetFile` processor:
   - **Input Directory**: Path to TS/NITF files
   - **File Filter**: `.*\.ts$` or `.*\.nitf$`
   - **Keep Source File**: `true` (for testing)

2. Connect to appropriate `ExecuteScript` processor

3. Add `LogAttribute` processor to view extracted metadata:
   - **Log Level**: `info`
   - **Attributes to Log**: `.*`

4. Start processors and check `nifi-app.log` for results

### Downstream Processing

#### Using Summary Attributes for Routing

Use flowfile attributes for quick filtering/routing without parsing JSON:

```
RouteOnAttribute:
  ${MISB.FrameCount:ge(1000)}     → High frame count flow
  ${MISB.GPSLatitudeMin:lt(0)}    → Southern hemisphere
  ${MISB.GPSLatitudeMin:ge(40)}   → North America region
```

#### Processing Individual Frames

The flowfile content contains ALL MISB frames as JSON. Use downstream processors:

**Option 1: SplitJson** - Create one flowfile per frame
```
ExtractTSMetadata → SplitJson ($.frames[*]) → ProcessFrame
```

Each output flowfile contains one frame:
```json
{
  "frame_index": 0,
  "GPSDateTime": "2025:09:07 02:48:34.660801Z",
  "GPSLatitude": "43.079140",
  "GPSLongitude": "-79.078220",
  ...
}
```

**Option 2: EvaluateJsonPath** - Extract specific frame data
```
ExtractTSMetadata → EvaluateJsonPath → UpdateAttribute
```

Extract attributes from JSON:
- `$.summary.total_frames` → `total.frames`
- `$.frames[0].GPSLatitude` → `first.frame.latitude`
- `$.frames[-1].GPSDateTime` → `last.frame.timestamp`

**Option 3: JoltTransformJSON** - Reshape data
Transform to different JSON structure for downstream systems.

**Option 4: ExecuteScript** - Custom processing
Process all frames in Groovy/Python:
```groovy
import groovy.json.JsonSlurper

def json = new JsonSlurper().parseText(flowFile.content)
json.frames.each { frame ->
    // Process each MISB frame
    if (frame.GPSLatitude as Double > 40.0) {
        // Frame is in target region
    }
}
```

#### Common Use Cases

- **Geospatial indexing**: Use GPS min/max for bounding box, individual frames for trajectory
- **Temporal queries**: Filter by first/last timestamp, analyze frame-by-frame timeline
- **Motion analysis**: Calculate velocity from frame GPS positions and timestamps
- **Quality control**: Validate frame counts, check for GPS gaps, verify coordinate ranges
- **Mission validation**: Extract mission IDs, tail numbers, verify platform data

## Testing

### Test with Real Files

Sample test files with actual MISB metadata are available at:
```
C:\Users\mathe\Desktop\HeleusDev\mft\samples\20250907-MQ2025365116-TACEX\
```

Contains:
- `niagra_falls_final_with_klv.ts` - 66MB TS file with MISB metadata
- `tindal_final_with_klv.ts` - TS file with MISB metadata
- `canberra.nitf` - NITF imagery file
- `tindal.nitf` - NITF imagery file

### Manual ExifTool Test

Test ExifTool directly on a sample file:

```bash
# TS file
perl C:\Image-ExifTool-13.51\exiftool -ee -X -c "%-.6f" niagra_falls_final_with_klv.ts

# NITF file
perl C:\Image-ExifTool-13.51\exiftool -U -b -X -c "%-.6f" canberra.nitf
```

Expected output: XML with MISB/NITF metadata tags.

## Debug Logging

Both scripts include **comprehensive debug logging** that's visible in `nifi-app.log`. This provides complete visibility into the extraction process.

### Log Output Format

Each file extraction is wrapped with clear start/end markers and includes detailed timing and progress information.

#### TS File Processing Logs

```
==================== TS_EXTRACT START: filename.ts ====================
TS_EXTRACT: Temp file created: C:\temp\nifi_ts_12345.ts
TS_EXTRACT: Wrote 66000000 bytes to temp file
TS_EXTRACT: Flowfile read completed in 245ms
TS_EXTRACT: Executing ExifTool command: cmd /c C:\Users\...\exiftool.bat -ee -X -c %-.6f ...
TS_EXTRACT: ExifTool completed in 15234ms with exit code: 0
TS_EXTRACT: ExifTool output size: 5242880 characters (5120 KB)
TS_EXTRACT: XML parsed in 523ms
TS_EXTRACT: Extracted 12 system attributes
TS_EXTRACT: Starting MISB frame extraction
TS_EXTRACT: Processed frame 0 (35 tags)
TS_EXTRACT: Processed frame 100 (35 tags)
TS_EXTRACT: Processed frame 200 (35 tags)
...
TS_EXTRACT: Extracted 5390 MISB frames (188650 total MISB tags)
TS_EXTRACT: First timestamp: 2025:09:07 02:48:34.660801Z
TS_EXTRACT: Last timestamp: 2025:09:07 02:52:09.702801Z
TS_EXTRACT: GPS bounds calculated from 5390 frames
TS_EXTRACT: Lat: 43.079140 to 43.081252, Lon: -79.078220 to -79.075108
TS_EXTRACT: Attributes added successfully
TS_EXTRACT: JSON generated in 1245ms, size: 12345678 chars (11.77 MB)
TS_EXTRACT: JSON written to flowfile in 890ms
TS_EXTRACT: SUCCESS - Extracted 19 attributes, 5390 MISB frames
TS_EXTRACT: Total processing time: 18234ms (18s)
TS_EXTRACT: Breakdown - Read:245ms, ExifTool:15234ms, Parse:523ms, JSON:1245ms, Write:890ms
==================== TS_EXTRACT END: filename.ts ====================
```

#### NITF File Processing Logs

```
==================== NITF_EXTRACT START: filename.nitf ====================
NITF_EXTRACT: Using extension: .nitf
NITF_EXTRACT: Temp file created: C:\temp\nifi_nitf_67890.nitf
NITF_EXTRACT: Wrote 8200000 bytes to temp file
NITF_EXTRACT: Flowfile read completed in 125ms
NITF_EXTRACT: Executing ExifTool command: cmd /c C:\Users\...\exiftool.bat -U -b -X -c %-.6f ...
NITF_EXTRACT: ExifTool completed in 3456ms with exit code: 0
NITF_EXTRACT: ExifTool output size: 45678 characters (44 KB)
NITF_EXTRACT: XML parsed in 89ms
NITF_EXTRACT: Found key field NITF.FileSecurityClassification = Unclassified
NITF_EXTRACT: Found key field NITF.OriginatorName = MQ-4C Triton
NITF_EXTRACT: Extracted 47 NITF tags from 5 namespaces
NITF_EXTRACT:   System: 8 tags
NITF_EXTRACT:   File: 3 tags
NITF_EXTRACT:   NITF: 28 tags
NITF_EXTRACT:   NITF.Image: 6 tags
NITF_EXTRACT:   Composite: 2 tags
NITF_EXTRACT: GPS coordinates found: 41.106802, -104.851006
NITF_EXTRACT: Created 5 convenience attributes
NITF_EXTRACT: Attributes added successfully
NITF_EXTRACT: SUCCESS - Extracted 52 attributes
NITF_EXTRACT: Total processing time: 3789ms (3s)
NITF_EXTRACT: Breakdown - Read:125ms, ExifTool:3456ms, Parse:89ms
==================== NITF_EXTRACT END: filename.nitf ====================
```

#### Error Logging

When failures occur, detailed error information is logged:

```
==================== TS_EXTRACT FAILED: filename.ts ====================
TS_EXTRACT: Exception after 523ms: java.io.IOException
TS_EXTRACT: Error message: Cannot run program "cmd"
TS_EXTRACT: Stack trace:
  java.io.IOException: Cannot run program "cmd"
  at java.lang.ProcessBuilder.start(ProcessBuilder.java:1048)
  at Script1.run(Script1.groovy:42)
  ...
```

### Viewing Logs

**Monitor in real-time:**
```bash
# Watch all extractions
tail -f C:\nifi-2.6.0\logs\nifi-app.log | grep "_EXTRACT"

# Watch only TS files
tail -f C:\nifi-2.6.0\logs\nifi-app.log | grep "TS_EXTRACT"

# Watch only NITF files
tail -f C:\nifi-2.6.0\logs\nifi-app.log | grep "NITF_EXTRACT"

# See only successes
tail -f C:\nifi-2.6.0\logs\nifi-app.log | grep "SUCCESS"

# See only failures
tail -f C:\nifi-2.6.0\logs\nifi-app.log | grep "FAILED"

# See timing breakdowns
tail -f C:\nifi-2.6.0\logs\nifi-app.log | grep "Breakdown"
```

**Search historical logs:**
```bash
# Find all extractions for a specific file
grep "filename.ts" C:\nifi-2.6.0\logs\nifi-app.log | grep "_EXTRACT"

# Count successful extractions
grep "TS_EXTRACT: SUCCESS" C:\nifi-2.6.0\logs\nifi-app.log | wc -l

# Find slow extractions (over 30 seconds)
grep "Total processing time: [3-9][0-9][0-9][0-9][0-9]ms" C:\nifi-2.6.0\logs\nifi-app.log
```

### Log Levels

The scripts use different log levels for different information:

| Level | Usage | Examples |
|-------|-------|----------|
| `INFO` | Major operations, results, timing | File start/end, extraction counts, GPS bounds |
| `DEBUG` | Detailed progress | Frame-by-frame updates, XML parsing steps |
| `WARN` | Non-fatal issues | Invalid GPS coordinates, missing optional fields |
| `ERROR` | Failures | ExifTool errors, parsing failures, exceptions |

**Adjust NiFi log level** in `conf/logback.xml`:
```xml
<!-- Show DEBUG messages from scripts -->
<logger name="org.apache.nifi.processors.script.ExecuteScript" level="DEBUG"/>
```

### What Gets Logged

**TS Files:**
- ✅ Temp file creation and size
- ✅ ExifTool command execution
- ✅ ExifTool execution time and exit code
- ✅ XML output size
- ✅ Frame extraction progress (every 100 frames)
- ✅ Total frame count and MISB tag count
- ✅ GPS timestamp range
- ✅ GPS coordinate bounds
- ✅ JSON generation size and time
- ✅ Complete timing breakdown

**NITF Files:**
- ✅ File extension detection
- ✅ Temp file creation and size
- ✅ ExifTool command execution
- ✅ ExifTool execution time and exit code
- ✅ XML output size
- ✅ Tag counts by namespace
- ✅ Key field values (classification, originator, GPS)
- ✅ Convenience attribute creation
- ✅ Complete timing breakdown

### Performance Monitoring

Use the timing breakdowns to identify bottlenecks:

**TS File Timing:**
- `Read` - Time to copy flowfile to temp file
- `ExifTool` - ExifTool execution (usually 80-90% of total time)
- `Parse` - XML parsing
- `JSON` - JSON structure creation
- `Write` - Writing JSON to flowfile content

**NITF File Timing:**
- `Read` - Time to copy flowfile to temp file
- `ExifTool` - ExifTool execution (usually 85-95% of total time)
- `Parse` - XML parsing

**Typical Performance:**
- Small TS (1-10 MB): 5-10 seconds
- Large TS (50-100 MB): 15-30 seconds
- Small NITF (1-10 MB): 3-5 seconds
- Large NITF (50+ MB): 10-20 seconds

## Automation Scripts

Python automation scripts are provided in `C:\Users\mathe\Desktop\HeleusDev\mft-scripts\`:

- `setup_nifi_processors.py` - Creates ExecuteScript processors via NiFi REST API
- `create_test_flow.py` - Creates complete test flow with GetFile and LogAttribute
- `start_processors.py` - Starts all processors in the flow
- `test_metadata_extraction.py` - Comprehensive end-to-end test with validation

## Troubleshooting

### ExifTool Not Found

**Symptom**: Flowfiles route to failure relationship, no metadata extracted

**Solution**:
1. Verify ExifTool batch file exists and has correct path
2. Test manually: `C:\Users\[username]\bin\exiftool.bat -ver`
3. Check NiFi logs for "ExifTool execution failed" errors

### No Metadata in Flowfiles

**Symptom**: Flowfiles pass through but no attributes added

**Solution**:
1. Check that test files contain actual metadata (not dummy data)
2. Verify ExifTool can read the files manually
3. Check `nifi-app.log` for script errors
4. Ensure `failure` relationship is auto-terminated or connected

### Script Compilation Errors

**Symptom**: Processor won't start, validation errors

**Solution**:
1. Ensure Script File path is absolute and correct
2. Verify Script Body is empty when using Script File
3. Check Groovy syntax in script files
4. Restart NiFi to reload scripts

### Connection Issues

**Symptom**: Files queue but don't process

**Solution**:
1. Verify processors have incoming/outgoing connections
2. Check that relationships are properly configured
3. Ensure processors are in RUNNING state
4. Look for back-pressure conditions

## Performance Considerations

- **TS Files**: Large files (50-100MB) with thousands of MISB frames may take 30-60 seconds to process
- **NITF Files**: Processing time depends on file size and metadata complexity
- **Concurrent Tasks**: Set to `1` to avoid overwhelming ExifTool
- **Scheduling**: Use `0 sec` (timer-driven) or `1 sec` depending on throughput needs

## Output Format

All metadata is added as flowfile attributes with namespace prefixes:
- `MISB.*` - Motion Imagery Standards Board metadata
- `NITF.*` - NITF format metadata
- `System.*` - File system information
- `File.*` - File format details
- `Composite.*` - Computed/derived metadata

## Compatibility

- **NiFi 1.27.x**: Fully compatible
- **NiFi 2.x**: Fully compatible
- **Windows**: Primary platform (uses `cmd /c` for batch execution)
- **Linux**: Modify script to call `exiftool` directly without batch wrapper

## License

These scripts use ExifTool (https://exiftool.org/) which is distributed under the Perl Artistic License.

## Support

For issues or questions:
- ExifTool documentation: https://exiftool.org/TagNames/
- MISB standards: https://gwg.nga.mil/misb/
- NITF documentation: https://www.gwg.nga.mil/ntb/baseline/docs/NITF_Standard/

## Version History

- **v1.0** (2026-02-23)
  - Initial release
  - TS metadata extraction with MISB GPS summarization
  - NITF metadata extraction with full header support
  - Windows batch file execution support
  - Comprehensive error handling
