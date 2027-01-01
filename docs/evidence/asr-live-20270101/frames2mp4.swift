import Foundation
import AVFoundation
import CoreGraphics
import ImageIO
import CoreVideo

let args = CommandLine.arguments
let dir = args.count > 1 ? args[1] : "/tmp/asr-frames"
let fps = args.count > 2 ? Int32(args[2]) ?? 6 : 6
let out = URL(fileURLWithPath: args.count > 3 ? args[3] : "/tmp/asr-demo.mp4")
let files = (try! FileManager.default.contentsOfDirectory(atPath: dir)).filter { $0.hasSuffix(".jpg") }.sorted()
guard let first = files.first, let src = CGImageSourceCreateWithURL(URL(fileURLWithPath: dir + "/" + first) as CFURL, nil), let img0 = CGImageSourceCreateImageAtIndex(src, 0, nil) else { print("no frames"); exit(1) }
let W = img0.width, H = img0.height
print("frames=\(files.count) size=\(W)x\(H) fps=\(fps)")

try? FileManager.default.removeItem(at: out)
let writer = try! AVAssetWriter(outputURL: out, fileType: .mp4)
let settings: [String: Any] = [
    AVVideoCodecKey: AVVideoCodecType.h264,
    AVVideoWidthKey: W, AVVideoHeightKey: H,
    AVVideoCompressionPropertiesKey: [AVVideoAverageBitRateKey: 2_200_000]
]
let input = AVAssetWriterInput(mediaType: .video, outputSettings: settings)
input.expectsMediaDataInRealTime = false
let attrs: [String: Any] = [
    kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
    kCVPixelBufferWidthKey as String: W, kCVPixelBufferHeightKey as String: H,
    kCVPixelBufferCGImageCompatibilityKey as String: true,
    kCVPixelBufferCGBitmapContextCompatibilityKey as String: true
]
let adaptor = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: input, sourcePixelBufferAttributes: attrs)
writer.add(input)
writer.startWriting()
writer.startSession(atSourceTime: .zero)
let cs = CGColorSpaceCreateDeviceRGB()
var i = 0
for f in files {
    while !input.isReadyForMoreMediaData { usleep(2000) }
    let url = URL(fileURLWithPath: dir + "/" + f)
    guard let s = CGImageSourceCreateWithURL(url as CFURL, nil), let cg = CGImageSourceCreateImageAtIndex(s, 0, nil) else { continue }
    var pb: CVPixelBuffer? = nil
    if adaptor.pixelBufferPool == nil { print("no pool"); exit(2) }
    CVPixelBufferPoolCreatePixelBuffer(nil, adaptor.pixelBufferPool!, &pb)
    guard let buf = pb else { continue }
    CVPixelBufferLockBaseAddress(buf, [])
    if let ctx = CGContext(data: CVPixelBufferGetBaseAddress(buf), width: W, height: H, bitsPerComponent: 8,
                           bytesPerRow: CVPixelBufferGetBytesPerRow(buf), space: cs,
                           bitmapInfo: CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue) {
        ctx.draw(cg, in: CGRect(x: 0, y: 0, width: W, height: H))
    }
    CVPixelBufferUnlockBaseAddress(buf, [])
    adaptor.append(buf, withPresentationTime: CMTime(value: CMTimeValue(i), timescale: CMTimeScale(fps)))
    i += 1
}
input.markAsFinished()
let sem = DispatchSemaphore(value: 0)
writer.finishWriting { sem.signal() }
sem.wait()
print("wrote \(out.path) status=\(writer.status.rawValue) frames=\(i)")
