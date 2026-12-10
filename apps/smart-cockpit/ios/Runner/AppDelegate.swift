import AVFAudio
import Flutter
import MediaPlayer
import MapKit
import Security
import UIKit

@main
@objc class AppDelegate: FlutterAppDelegate, FlutterImplicitEngineDelegate, MPMediaPickerControllerDelegate {
    private var pickerReply: FlutterResult?
    private var reference: AVAudioPlayer?
    private var backgroundObserver: NSObjectProtocol?
    private var discovery: CockpitDiscovery?

    func didInitializeImplicitFlutterEngine(_ engineBridge: FlutterImplicitEngineBridge) {
        if backgroundObserver == nil {
            backgroundObserver = NotificationCenter.default.addObserver(
                forName: UIApplication.willResignActiveNotification, object: nil, queue: .main
            ) { [weak self] _ in self?.reference?.stop() }
        }
        GeneratedPluginRegistrant.register(with: engineBridge.pluginRegistry)
        engineBridge.applicationRegistrar.register(DestinationMapFactory(), withId: "cockpit/destination")
        let channel = FlutterMethodChannel(name: "dev.jxl.cockpit/platform",
            binaryMessenger: engineBridge.applicationRegistrar.messenger())
        channel.setMethodCallHandler { [weak self] call, result in
            self?.handle(call, result: result)
        }
    }

    func mediaPicker(_ mediaPicker: MPMediaPickerController, didPickMediaItems collection: MPMediaItemCollection) {
        let player = MPMusicPlayerController.systemMusicPlayer
        player.setQueue(with: collection)
        player.play()
        finishPicker(mediaPicker)
    }

    func mediaPickerDidCancel(_ mediaPicker: MPMediaPickerController) { finishPicker(mediaPicker) }

    private func finishPicker(_ picker: MPMediaPickerController) {
        let reply = pickerReply
        pickerReply = nil
        picker.dismiss(animated: true) { reply?(nil) }
    }

    private func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
        let player = MPMusicPlayerController.systemMusicPlayer
        let allowed = MPMediaLibrary.authorizationStatus() == .authorized
        switch call.method {
        case "discoverCompanion":
            guard discovery == nil, let name = call.arguments as? String,
                name.range(of: "^JXL-[0-9a-f]{16}$", options: .regularExpression) != nil else { result(nil); return }
            let search = CockpitDiscovery(name: name) { [weak self] address in
                self?.discovery = nil
                result(address)
            }
            discovery = search
            search.start()
        case "loadDestinationShortcuts":
            result(UserDefaults.standard.string(forKey: "destinations"))
        case "saveDestinationShortcuts":
            UserDefaults.standard.set(call.arguments as? String, forKey: "destinations")
            result(nil)
        case "loadAppearance":
            result(UserDefaults.standard.string(forKey: "appearance"))
        case "saveAppearance":
            UserDefaults.standard.set(call.arguments as? String, forKey: "appearance")
            result(nil)
        case "loadLayout":
            result(UserDefaults.standard.string(forKey: "dashboard_layout"))
        case "saveLayout":
            UserDefaults.standard.set(call.arguments as? String, forKey: "dashboard_layout")
            result(nil)
        case "loadPairing", "savePairing", "forgetPairing":
            pairing(call, result: result)
        case "playSoundReference":
            guard let wave = call.arguments as? FlutterStandardTypedData,
                  wave.data.count == 176444 else {
                result(FlutterError(code: "invalid_clip", message: "Invalid reference clip.", details: nil))
                return
            }
            do {
                reference?.stop()
                let clip = try AVAudioPlayer(data: wave.data)
                reference = clip
                if clip.play() { result(nil) }
                else { result(FlutterError(code: "audio", message: "Playback unavailable.", details: nil)) }
            } catch {
                result(FlutterError(code: "audio", message: "Playback unavailable.", details: nil))
            }
        case "stopSoundReference":
            reference?.stop()
            reference = nil
            result(nil)
        case "mediaAccess":
            MPMediaLibrary.requestAuthorization { status in
                DispatchQueue.main.async {
                    if status == .authorized { result(nil) }
                    else { result(FlutterError(code: "music_access", message: "Apple Music access was not granted.", details: nil)) }
                }
            }
        case "pickMusic":
            guard pickerReply == nil, let scene = UIApplication.shared.connectedScenes
                .compactMap({ $0 as? UIWindowScene }).first(where: { $0.activationState == .foregroundActive }),
                let presenter = scene.windows.first(where: { $0.isKeyWindow })?.rootViewController,
                presenter.presentedViewController == nil else {
                result(FlutterError(code: "picker", message: "Music picker unavailable.", details: nil))
                return
            }
            MPMediaLibrary.requestAuthorization { status in
                DispatchQueue.main.async {
                    guard status == .authorized, self.pickerReply == nil,
                          presenter.viewIfLoaded?.window != nil, presenter.presentedViewController == nil else {
                        result(FlutterError(code: "music_access", message: "Music library unavailable.", details: nil))
                        return
                    }
                    let picker = MPMediaPickerController(mediaTypes: .music)
                    self.pickerReply = result
                    picker.delegate = self
                    picker.isModalInPresentation = true
                    presenter.present(picker, animated: true)
                }
            }
        case "mediaState":
            guard allowed, let track = player.nowPlayingItem else {
                result([String: Any]())
                return
            }
            var state: [String: Any] = ["title": track.title ?? "", "artist": track.artist ?? "",
                "source": "Apple Music", "controllable": true, "canNext": true, "canPrevious": true, "canToggle": true,
                "playing": player.playbackState == .playing]
            if track.playbackDuration.isFinite, player.currentPlaybackTime.isFinite {
                state["duration"] = track.playbackDuration * 1000
                state["position"] = player.currentPlaybackTime * 1000
            }
            if let image = track.artwork?.image(at: CGSize(width: 160, height: 160)),
                let bytes = image.jpegData(compressionQuality: 0.75) {
                state["artwork"] = FlutterStandardTypedData(bytes: bytes)
            }
            result(state)
        case "mediaControl":
            guard allowed, player.nowPlayingItem != nil else {
                result(FlutterError(code: "music_access", message: "Start Apple Music playback first.", details: nil))
                return
            }
            switch call.arguments as? String {
            case "next": player.skipToNextItem()
            case "previous": player.skipToPreviousItem()
            case "toggle":
                if player.playbackState == .playing { player.pause() } else { player.play() }
            default:
                result(FlutterError(code: "invalid_command", message: nil, details: nil))
                return
            }
            result(nil)
        case "openMusic":
            open(URL(string: "https://music.apple.com/"), result: result)
        case "navigate":
            guard let destination = call.arguments as? String, !destination.isEmpty, destination.count <= 250 else {
                result(FlutterError(code: "invalid_destination", message: "Enter a destination.", details: nil))
                return
            }
            var url = URLComponents(string: "https://www.google.com/maps/dir/")!
            url.queryItems = [
                URLQueryItem(name: "api", value: "1"),
                URLQueryItem(name: "travelmode", value: "driving"),
                URLQueryItem(name: "destination", value: destination)
            ]
            open(url.url, result: result)
        default:
            result(FlutterMethodNotImplemented)
        }
    }

    private func pairing(_ call: FlutterMethodCall, result: FlutterResult) {
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: "dev.jxl.smart-cockpit.pairing",
            kSecAttrAccount as String: "controller-v1"]
        var status: OSStatus
        switch call.method {
        case "loadPairing":
            var lookup = query
            lookup[kSecReturnData as String] = true
            lookup[kSecMatchLimit as String] = kSecMatchLimitOne
            var item: CFTypeRef?
            status = SecItemCopyMatching(lookup as CFDictionary, &item)
            if status == errSecSuccess, let data = item as? Data, let value = String(data: data, encoding: .utf8) {
                result(value)
                return
            }
            if status == errSecItemNotFound { result(nil); return }
        case "savePairing":
            guard let value = call.arguments as? String, let data = value.data(using: .utf8),
                    (1...512).contains(data.count) else {
                result(FlutterError(code: "invalid_pairing", message: "Invalid pairing data.", details: nil))
                return
            }
            let update = [kSecValueData as String: data]
            status = SecItemUpdate(query as CFDictionary, update as CFDictionary)
            if status == errSecItemNotFound {
                var newItem = query
                newItem[kSecValueData as String] = data
                newItem[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
                status = SecItemAdd(newItem as CFDictionary, nil)
            }
            if status == errSecSuccess { result(nil); return }
        default:
            status = SecItemDelete(query as CFDictionary)
            if status == errSecSuccess || status == errSecItemNotFound { result(nil); return }
        }
        result(FlutterError(code: "secure_storage", message: "Could not access saved pairing.", details: nil))
    }

    private func open(_ url: URL?, result: @escaping FlutterResult) {
        guard let url else {
            result(FlutterError(code: "invalid_url", message: nil, details: nil))
            return
        }
        UIApplication.shared.open(url) { success in
            if success { result(nil) }
            else { result(FlutterError(code: "unavailable", message: "Could not open the app or website.", details: nil)) }
        }
    }
}

private final class CockpitDiscovery: NSObject, NetServiceBrowserDelegate, NetServiceDelegate {
    let name: String
    var completion: ((String?) -> Void)?
    let browser = NetServiceBrowser()
    var found: NetService?

    init(name: String, completion: @escaping (String?) -> Void) {
        self.name = name
        self.completion = completion
    }

    func start() {
        browser.delegate = self
        browser.searchForServices(ofType: "_jxl-cockpit._tcp.", inDomain: "local.")
        DispatchQueue.main.asyncAfter(deadline: .now() + 4.5) { [weak self] in self?.finish(nil) }
    }

    func netServiceBrowser(_ browser: NetServiceBrowser, didFind service: NetService, moreComing: Bool) {
        guard service.name == name, found == nil else { return }
        found = service
        service.delegate = self
        service.resolve(withTimeout: 3)
    }

    func netServiceDidResolveAddress(_ sender: NetService) {
        guard sender.port == 8443, let record = sender.txtRecordData(),
            let bytes = NetService.dictionary(fromTXTRecord: record)["ipv4"] else { finish(nil); return }
        finish(String(data: bytes, encoding: .ascii))
    }

    private func finish(_ address: String?) {
        guard let callback = completion else { return }
        completion = nil
        browser.stop()
        found?.stop()
        callback(address)
    }
}

private final class DestinationMapFactory: NSObject, FlutterPlatformViewFactory {
    func createArgsCodec() -> FlutterMessageCodec & NSObjectProtocol { FlutterStandardMessageCodec.sharedInstance() }
    func create(withFrame frame: CGRect, viewIdentifier viewId: Int64, arguments args: Any?) -> FlutterPlatformView {
        DestinationPreview(frame: frame, query: args as? String ?? "")
    }
}

private final class DestinationPreview: NSObject, FlutterPlatformView {
    private let container: UIView
    private let map: MKMapView
    private let search: MKLocalSearch

    init(frame: CGRect, query: String) {
        container = UIView(frame: frame)
        map = MKMapView(frame: container.bounds)
        let request = MKLocalSearch.Request()
        request.naturalLanguageQuery = query
        search = MKLocalSearch(request: request)
        super.init()
        let label = UILabel(frame: container.bounds)
        label.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        label.textAlignment = .center
        label.text = "Finding destination…"
        container.addSubview(label)
        search.start { [weak self, weak label] response, _ in
            guard let self = self else { return }
            guard let item = response?.mapItems.first else {
                label?.text = "Destination could not be located"
                return
            }
            label?.removeFromSuperview()
            self.map.frame = self.container.bounds
            self.map.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            let pin = MKPointAnnotation()
            pin.coordinate = item.placemark.coordinate
            pin.title = item.name
            self.map.addAnnotation(pin)
            self.map.setRegion(MKCoordinateRegion(center: pin.coordinate,
                latitudinalMeters: 2000, longitudinalMeters: 2000), animated: false)
            self.container.addSubview(self.map)
        }
    }

    func view() -> UIView { container }
    deinit { search.cancel() }
}
