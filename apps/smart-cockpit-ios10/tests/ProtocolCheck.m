#import "../LegacyProtocol.h"
#include <assert.h>
int main(void) {
    @autoreleasepool {
        assert(PrivateIPv4(@"192.168.1.2"));
        assert(PrivateIPv4(@"172.31.0.1"));
        for (NSString *bad in @[@"8.8.8.8",@"172.32.1.2",@"127.0.0.1",@"10.0.0.01",@"10.0.0.1/path"]) assert(!PrivateIPv4(bad));
        NSString *pin=[@"" stringByPaddingToLength:64 withString:@"A" startingAtIndex:0];
        assert([NormalizedPin(pin) isEqual:pin.lowercaseString]);
        assert(!NormalizedPin(@"ab") && !ValidToken(pin,32));
        assert(ValidToken([pin substringToIndex:32],32));
        assert(StateSummary(@{@"protocol":@1})==nil);
        NSDictionary *sim=@{@"mode":@"simulated",@"schema":@1,@"controls":@[@{@"id":@"volume",@"value":@7}],@"reverse":@"Active"};
        NSString *summary=StateSummary(@{@"protocol":@2,@"cockpitControls":sim});
        assert([summary containsString:@"Simulated car"] && [summary containsString:@"Engaged"] && [summary containsString:@"7"]);
        NSString *stale=StateSummary(@{@"protocol":@2,@"connected":@YES,@"fresh":@NO,@"level":@8});
        assert([stale containsString:@"Unknown"]);
        puts("Legacy endpoint, credential and state checks passed.");
    }
    return 0;
}
