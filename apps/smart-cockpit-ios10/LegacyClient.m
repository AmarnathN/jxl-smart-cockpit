#import "LegacyClient.h"
#import "LegacyProtocol.h"
#import <Security/Security.h>
#import <CommonCrypto/CommonDigest.h>

static NSDictionary *KeyQuery(void) {
    return @{(__bridge id)kSecClass:(__bridge id)kSecClassGenericPassword,
             (__bridge id)kSecAttrService:@"dev.jxl.legacy.trust.v1",
             (__bridge id)kSecAttrAccount:@"companion"};
}

@interface LegacyClient () <NSURLSessionDelegate, NSURLSessionTaskDelegate>
@end
@implementation LegacyClient {
    NSString *_address, *_pin, *_credential, *_oneTime, *_sessionToken;
    NSURLSession *_transport;
    BOOL _busy, _paired;
    NSUInteger _generation;
}
@synthesize paired = _paired;

- (instancetype)init {
    if ((self = [super init])) {
        NSMutableDictionary *query = [KeyQuery() mutableCopy];
        query[(__bridge id)kSecReturnData] = @YES;
        CFTypeRef item = NULL;
        if (SecItemCopyMatching((__bridge CFDictionaryRef)query, &item) == errSecSuccess) {
            NSData *data = CFBridgingRelease(item);
            id saved = [NSJSONSerialization JSONObjectWithData:data options:0 error:nil];
            if ([saved isKindOfClass:NSDictionary.class] && PrivateIPv4(saved[@"address"]) &&
                NormalizedPin(saved[@"pin"]) && ValidToken(saved[@"key"],32)) {
                _address=saved[@"address"]; _pin=NormalizedPin(saved[@"pin"]); _credential=saved[@"key"]; _paired=YES;
            }
        }
    }
    return self;
}

- (BOOL)startPairing:(NSString *)ip fingerprint:(NSString *)pin code:(NSString *)code {
    NSString *canonical = NormalizedPin(pin);
    if (_busy || _paired || !PrivateIPv4(ip) || !canonical || !ValidToken(code,32)) return NO;
    // Preserve the candidate key if an enrollment reply was lost.
    if (![_address isEqual:ip] || ![_pin isEqual:canonical] || ![_oneTime isEqual:code]) {
        NSMutableDictionary *query = [KeyQuery() mutableCopy];
        OSStatus existing = SecItemCopyMatching((__bridge CFDictionaryRef)query, NULL);
        if (existing != errSecItemNotFound) return NO;
        uint8_t bytes[24];
        if (SecRandomCopyBytes(kSecRandomDefault,sizeof(bytes),bytes) != errSecSuccess) return NO;
        NSString *key=[[NSData dataWithBytes:bytes length:sizeof(bytes)] base64EncodedStringWithOptions:0];
        [self pause];
        _credential=[[key stringByReplacingOccurrencesOfString:@"+" withString:@"-"] stringByReplacingOccurrencesOfString:@"/" withString:@"_"];
        _oneTime=[code copy]; _address=[ip copy]; _pin=canonical;
    }
    [self refresh];
    return YES;
}

- (void)pause {
    _generation++; _busy=NO; _sessionToken=nil;
    [_transport invalidateAndCancel]; _transport=nil;
}

- (void)URLSession:(NSURLSession *)session didReceiveChallenge:(NSURLAuthenticationChallenge *)c
 completionHandler:(void (^)(NSURLSessionAuthChallengeDisposition, NSURLCredential *))complete {
    NSURLProtectionSpace *space=c.protectionSpace;
    SecTrustRef trust=space.serverTrust;
    if (session==_transport && [space.authenticationMethod isEqual:NSURLAuthenticationMethodServerTrust] &&
        [space.host isEqual:_address] && space.port==8443 && trust && SecTrustGetCertificateCount(trust)>0) {
        NSData *der=CFBridgingRelease(SecCertificateCopyData(SecTrustGetCertificateAtIndex(trust,0)));
        unsigned char digest[CC_SHA256_DIGEST_LENGTH];
        CC_SHA256(der.bytes,(CC_LONG)der.length,digest);
        NSMutableString *hex=[NSMutableString stringWithCapacity:64];
        for (NSUInteger i=0;i<sizeof(digest);i++) [hex appendFormat:@"%02x",digest[i]];
        if ([hex isEqual:_pin]) {
            complete(NSURLSessionAuthChallengeUseCredential,[NSURLCredential credentialForTrust:trust]); return;
        }
    }
    complete(NSURLSessionAuthChallengeCancelAuthenticationChallenge,nil);
}

- (void)URLSession:(NSURLSession *)session task:(NSURLSessionTask *)task
 willPerformHTTPRedirection:(NSHTTPURLResponse *)response newRequest:(NSURLRequest *)request
 completionHandler:(void (^)(NSURLRequest *))complete { complete(nil); }

- (void)request:(NSString *)path bearer:(NSString *)token candidate:(NSString *)candidate
 done:(void (^)(NSInteger,NSDictionary *))done {
    if (!_transport) {
        NSURLSessionConfiguration *config=NSURLSessionConfiguration.ephemeralSessionConfiguration;
        config.URLCredentialStorage=nil; config.HTTPCookieStorage=nil; config.URLCache=nil;
        config.connectionProxyDictionary=@{};
        config.TLSMinimumSupportedProtocol=kTLSProtocol12;
        _transport=[NSURLSession sessionWithConfiguration:config delegate:self delegateQueue:NSOperationQueue.mainQueue];
    }
    NSURL *url=[NSURL URLWithString:[NSString stringWithFormat:@"https://%@:8443/v2/%@",_address,path]];
    NSMutableURLRequest *req=[NSMutableURLRequest requestWithURL:url cachePolicy:NSURLRequestReloadIgnoringLocalCacheData timeoutInterval:5];
    req.HTTPMethod=[path isEqual:@"state"]?@"GET":@"POST";
    [req setValue:[@"Bearer " stringByAppendingString:token] forHTTPHeaderField:@"Authorization"];
    if (candidate) [req setValue:candidate forHTTPHeaderField:@"X-Cockpit-Device-Key"];
    NSUInteger generation=_generation;
    [[_transport dataTaskWithRequest:req completionHandler:^(NSData *data,NSURLResponse *res,NSError *error){
        if (generation!=self->_generation) return;
        NSDictionary *json=nil;
        if (!error && data.length && data.length<=16384) {
            id decoded=[NSJSONSerialization JSONObjectWithData:data options:0 error:nil];
            if ([decoded isKindOfClass:NSDictionary.class]) json=decoded;
        }
        done(json ? [(NSHTTPURLResponse *)res statusCode] : 0,json);
    }] resume];
}

- (void)finish:(NSString *)status { _busy=NO; if(self.display) self.display(status); }

- (void)openSession:(BOOL)mayEnroll {
    [self request:@"session" bearer:_credential candidate:nil done:^(NSInteger code,NSDictionary *json){
        if (mayEnroll && self->_oneTime && code==401 && [json[@"error"] isEqual:@"authentication_required"]) {
            [self request:@"enroll" bearer:self->_oneTime candidate:self->_credential done:^(NSInteger status,NSDictionary *reply){
                if (status==200 && [reply[@"enrolled"] isEqual:@YES]) [self openSession:NO];
                else [self finish:@"Enrollment unavailable. Check the code, fingerprint and private network."];
            }];
            return;
        }
        if (code!=200 || !ValidToken(json[@"session"],43)) {
            [self finish:@"Secure session unavailable. Check network, address, and Companion pairing."]; return;
        }
        if (!self->_paired) {
            NSMutableDictionary *entry=[KeyQuery() mutableCopy];
            entry[(__bridge id)kSecAttrAccessible]=(__bridge id)kSecAttrAccessibleWhenUnlockedThisDeviceOnly;
            entry[(__bridge id)kSecValueData]=[NSJSONSerialization dataWithJSONObject:@{@"address":self->_address,@"pin":self->_pin,@"key":self->_credential} options:0 error:nil];
            if (SecItemAdd((__bridge CFDictionaryRef)entry,NULL)!=errSecSuccess) {
                [self finish:@"Could not save verified pairing. Unlock the iPad and retry."]; return;
            }
            self->_paired=YES; self->_oneTime=nil;
        }
        self->_sessionToken=json[@"session"]; [self readState];
    }];
}

- (void)readState {
    [self request:@"state" bearer:_sessionToken candidate:nil done:^(NSInteger code,NSDictionary *json){
        if (code==401) self->_sessionToken=nil;
        NSString *text=code==200 ? StateSummary(json) : nil;
        [self finish:text ?: @"State unavailable · Waiting for Companion"];
    }];
}

- (void)refresh {
    if (_busy || !_credential) return;
    _busy=YES;
    if (_sessionToken) [self readState]; else [self openSession:!_paired];
}
@end
