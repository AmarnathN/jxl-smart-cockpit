#import <Foundation/Foundation.h>

@interface LegacyClient : NSObject
@property(nonatomic,readonly) BOOL paired;
@property(nonatomic,copy) void (^display)(NSString *text);
- (BOOL)startPairing:(NSString *)ip fingerprint:(NSString *)pin code:(NSString *)code;
- (void)refresh;
- (void)pause;
@end
